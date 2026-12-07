package lab.database.advisory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Advisory lock, lock queue cấp bảng và truy vết blocking chain. */
public final class AdvisoryLocksLab {

    public static final long REPORT_JOB_KEY = 42L;

    /**
     * Truy vết cây blocking: gốc = pid đang chặn người khác nhưng bản thân không bị ai chặn.
     * Trả về mỗi gốc + tổng số phiên bị chặn (trực tiếp lẫn gián tiếp) phía sau nó.
     */
    public static final String BLOCKING_TREE_SQL = """
            WITH RECURSIVE edges AS (
                SELECT a.pid, b.blocker
                FROM pg_stat_activity a
                CROSS JOIN LATERAL unnest(pg_blocking_pids(a.pid)) AS b(blocker)
            ),
            tree AS (
                SELECT e.blocker AS root, e.pid, 1 AS depth
                FROM edges e
                WHERE e.blocker NOT IN (SELECT pid FROM edges)
                UNION
                SELECT t.root, e.pid, t.depth + 1
                FROM tree t JOIN edges e ON e.blocker = t.pid
            )
            SELECT t.root,
                   count(DISTINCT t.pid)        AS blocked_total,
                   max(t.depth)                 AS max_depth,
                   r.state                      AS root_state,
                   now() - r.xact_start         AS root_xact_age,
                   left(r.query, 60)            AS root_query
            FROM tree t JOIN pg_stat_activity r ON r.pid = t.root
            GROUP BY t.root, r.state, r.xact_start, r.query
            ORDER BY blocked_total DESC""";

    private AdvisoryLocksLab() {
    }

    static Connection begin(DataSource ds) throws SQLException {
        Connection c = ds.getConnection();
        c.setAutoCommit(false);
        return c;
    }

    static void exec(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute(sql);
        }
    }

    static boolean bool(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getBoolean(1);
        }
    }

    static long scalar(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    static int pid(Connection c) throws SQLException {
        return (int) scalar(c, "SELECT pg_backend_pid()");
    }

    // ----------------------------------------- 1. session vs transaction level

    public record ScopeOutcome(boolean sessionHeldAfterRollback, boolean xactHeldAfterCommit,
                               boolean heldAfterOneUnlockOfTwo, long advisoryRowsInPgLocks) {
    }

    public static ScopeOutcome sessionVsXact(DataSource ds) throws SQLException {
        try (Connection a = ds.getConnection(); Connection b = ds.getConnection()) {
            // session-level: lấy TRONG transaction rồi rollback → vẫn còn giữ
            a.setAutoCommit(false);
            exec(a, "SELECT pg_advisory_lock(1)");
            a.rollback();
            boolean sessionHeld = !bool(b, "SELECT pg_try_advisory_lock(1)");
            exec(a, "SELECT pg_advisory_unlock(1)");

            // xact-level: tự nhả khi commit
            exec(a, "SELECT pg_advisory_xact_lock(2)");
            a.commit();
            boolean xactHeld = !bool(b, "SELECT pg_try_advisory_lock(2)");
            exec(b, "SELECT pg_advisory_unlock(2)");
            a.setAutoCommit(true);

            // reentrant: lock 2 lần phải unlock 2 lần
            exec(a, "SELECT pg_advisory_lock(3)");
            exec(a, "SELECT pg_advisory_lock(3)");
            exec(a, "SELECT pg_advisory_unlock(3)");
            boolean stillHeld = !bool(b, "SELECT pg_try_advisory_lock(3)");
            long rows;
            try (PreparedStatement ps = b.prepareStatement(
                    "SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND pid = ?")) {
                ps.setInt(1, pid(a));
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    rows = rs.getLong(1);
                }
            }
            exec(a, "SELECT pg_advisory_unlock_all()");
            return new ScopeOutcome(sessionHeld, xactHeld, stillHeld, rows);
        }
    }

    // ------------------------------------ 2. singleton job trên nhiều "node"

    /** N node cùng lúc chạy job "báo cáo cuối ngày"; chỉ node lấy được try-lock mới chạy. */
    public static int singletonJob(DataSource ds, int nodes) throws Exception {
        AtomicInteger ran = new AtomicInteger();
        CyclicBarrier barrier = new CyclicBarrier(nodes);
        ExecutorService pool = Executors.newFixedThreadPool(nodes);
        try {
            List<Future<?>> fs = new ArrayList<>();
            for (int i = 0; i < nodes; i++) {
                fs.add(pool.submit(() -> {
                    try (Connection c = begin(ds)) {
                        barrier.await();
                        if (bool(c, "SELECT pg_try_advisory_xact_lock(" + REPORT_JOB_KEY + ")")) {
                            ran.incrementAndGet();
                            Thread.sleep(300); // "chạy báo cáo" — các node khác đã bỏ cuộc ngay
                        }
                        c.commit(); // xact lock tự nhả
                    }
                    return null;
                }));
            }
            for (Future<?> f : fs) {
                f.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        return ran.get();
    }

    // ---------------------------- 3. session lock rò qua connection pool

    /**
     * Mô phỏng pool 1 connection: request A lấy session advisory lock rồi quên unlock (exception),
     * trả connection về pool. Request C (connection khác) không lấy được khóa — mãi mãi, cho tới khi
     * connection "bẩn" bị đóng. Request B tái sử dụng đúng connection đó thì lại lấy được (reentrant!).
     */
    public record LeakOutcome(boolean otherConnectionCanLock, boolean sameConnectionCanLock,
                              boolean otherCanLockAfterDiscardAll) {
    }

    public static LeakOutcome sessionLockLeak(DataSource ds) throws SQLException {
        try (Connection pooled = ds.getConnection(); Connection other = ds.getConnection()) {
            // request A
            try {
                exec(pooled, "SELECT pg_advisory_lock(" + REPORT_JOB_KEY + ")");
                throw new IllegalStateException("bug: exception trước khi unlock");
            } catch (IllegalStateException expected) {
                // connection quay về pool, khóa vẫn còn
            }
            boolean otherOk = bool(other, "SELECT pg_try_advisory_lock(" + REPORT_JOB_KEY + ")");
            boolean sameOk = bool(pooled, "SELECT pg_try_advisory_lock(" + REPORT_JOB_KEY + ")"); // request B
            exec(pooled, "DISCARD ALL"); // điều pool nên làm khi trả connection (hoặc pg_advisory_unlock_all)
            boolean afterDiscard = bool(other, "SELECT pg_try_advisory_lock(" + REPORT_JOB_KEY + ")");
            exec(other, "SELECT pg_advisory_unlock_all()");
            return new LeakOutcome(otherOk, sameOk, afterDiscard);
        }
    }

    // ------------------------------- 4. giới hạn số advisory lock trong bộ nhớ

    public record CapacityOutcome(long maxLocksPerTx, long maxConnections, int acquiredBeforeError,
                                  String sqlState) {
    }

    /** Advisory lock nằm trong shared lock table → có giới hạn, khác hẳn row lock. */
    public static CapacityOutcome advisoryCapacity(DataSource ds, int tryCount) throws SQLException {
        try (Connection c = begin(ds)) {
            long maxLocks = scalar(c, "SELECT current_setting('max_locks_per_transaction')::int");
            long maxConn = scalar(c, "SELECT current_setting('max_connections')::int");
            int acquired = 0;
            String state = "OK";
            try (PreparedStatement ps = c.prepareStatement("SELECT pg_advisory_xact_lock(?)")) {
                for (int i = 1; i <= tryCount; i++) {
                    ps.setLong(1, 1_000_000L + i);
                    ps.executeQuery().close();
                    acquired++;
                }
            } catch (SQLException e) {
                state = e.getSQLState();
            }
            c.rollback();
            return new CapacityOutcome(maxLocks, maxConn, acquired, state);
        }
    }

    // ------------------------ 5. DDL xếp hàng: 1 transaction dài chặn N query

    public record PileUp(int readersBlocked, List<Map<String, Object>> tree, long readerAvgWaitMs,
                         String ddlState) {
    }

    /**
     * T0: BEGIN; SELECT ... FROM accounts (giữ AccessShareLock tới khi kết thúc tx) rồi "quên" commit.
     * T1: ALTER TABLE accounts ADD COLUMN ... → cần AccessExclusiveLock → chờ T0.
     * R1..Rn: SELECT thường → AccessShareLock KHÔNG xung đột với T0, nhưng xung đột với ALTER đang
     *         chờ phía trước trong hàng đợi → tất cả xếp hàng sau ALTER.
     *
     * @param ddlLockTimeoutMs 0 = không đặt lock_timeout cho ALTER (sự cố); > 0 = cách phòng tránh.
     */
    public static PileUp ddlPileUp(DataSource ds, int readers, long ddlLockTimeoutMs) throws Exception {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE IF EXISTS accounts");
            st.execute("CREATE TABLE accounts (id INT PRIMARY KEY, balance INT NOT NULL)");
            st.execute("INSERT INTO accounts SELECT g, 100 FROM generate_series(1,1000) g");
        }
        ExecutorService pool = Executors.newFixedThreadPool(readers + 1);
        List<Connection> conns = new ArrayList<>();
        try (Connection t0 = begin(ds); Connection obs = ds.getConnection()) {
            exec(t0, "SELECT count(*) FROM accounts"); // giữ AccessShareLock, rồi đứng yên (idle in transaction)

            Connection ddl = begin(ds);
            conns.add(ddl);
            if (ddlLockTimeoutMs > 0) {
                exec(ddl, "SET LOCAL lock_timeout = '" + ddlLockTimeoutMs + "ms'");
            }
            int ddlPid = pid(ddl);
            Future<String> ddlF = pool.submit(() -> {
                try {
                    exec(ddl, "ALTER TABLE accounts ADD COLUMN note TEXT");
                    ddl.commit();
                    return "OK";
                } catch (SQLException e) {
                    ddl.rollback();
                    return e.getSQLState();
                }
            });
            if (ddlLockTimeoutMs == 0) {
                waitBlocked(obs, ddlPid);
            } else {
                ddlF.get(5, TimeUnit.SECONDS); // ALTER bỏ cuộc sau lock_timeout
            }

            List<Future<Long>> rs = new ArrayList<>();
            for (int i = 0; i < readers; i++) {
                Connection r = ds.getConnection();
                conns.add(r);
                rs.add(pool.submit(() -> {
                    long t = System.nanoTime();
                    scalar(r, "SELECT sum(balance) FROM accounts");
                    return (System.nanoTime() - t) / 1_000_000;
                }));
            }
            Thread.sleep(500); // để các reader kịp vào hàng đợi (hoặc chạy xong)

            int blocked = (int) scalar(obs, "SELECT count(*) FROM pg_stat_activity "
                    + "WHERE wait_event_type = 'Lock' AND query LIKE 'SELECT sum(balance)%'");
            List<Map<String, Object>> tree = new ArrayList<>();
            try (Statement st = obs.createStatement(); ResultSet r = st.executeQuery(BLOCKING_TREE_SQL)) {
                while (r.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    int root = r.getInt("root");
                    row.put("root", root == pid(t0) ? "T0(idle tx)" : String.valueOf(root));
                    row.put("blocked_total", r.getInt("blocked_total"));
                    row.put("max_depth", r.getInt("max_depth"));
                    row.put("root_state", r.getString("root_state"));
                    row.put("root_query", r.getString("root_query"));
                    tree.add(row);
                }
            }

            t0.commit(); // "kill"/commit gốc → cả chuỗi chạy
            String ddlState = ddlF.get(10, TimeUnit.SECONDS);
            long sum = 0;
            for (Future<Long> f : rs) {
                sum += f.get(10, TimeUnit.SECONDS);
            }
            return new PileUp(blocked, tree, sum / readers, ddlState);
        } finally {
            for (Connection c : conns) {
                c.close();
            }
            pool.shutdownNow();
        }
    }

    static void waitBlocked(Connection obs, int pid) throws Exception {
        for (int i = 0; i < 300; i++) {
            if (scalar(obs, "SELECT cardinality(pg_blocking_pids(" + pid + "))") > 0) {
                return;
            }
            Thread.sleep(10);
        }
        throw new IllegalStateException("pid " + pid + " không bị block");
    }
}
