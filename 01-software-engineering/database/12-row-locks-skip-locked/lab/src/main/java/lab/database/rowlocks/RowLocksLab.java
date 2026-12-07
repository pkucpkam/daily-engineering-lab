package lab.database.rowlocks;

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

/** Các thí nghiệm về row-level lock của PostgreSQL. */
public final class RowLocksLab {

    public static final String LOCK_NOT_AVAILABLE = "55P03";
    public static final List<String> MODES = List.of("FOR KEY SHARE", "FOR SHARE", "FOR NO KEY UPDATE", "FOR UPDATE");

    private RowLocksLab() {
    }

    // ------------------------------------------------------------------ setup

    public static void setup(DataSource ds) throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE IF EXISTS orders; DROP TABLE IF EXISTS customers; DROP TABLE IF EXISTS jobs");
            st.execute("CREATE TABLE customers (id INT PRIMARY KEY, name TEXT NOT NULL, tier TEXT NOT NULL DEFAULT 'STD')");
            st.execute("""
                    CREATE TABLE orders (
                        id          INT PRIMARY KEY,
                        customer_id INT NOT NULL REFERENCES customers(id),
                        status      TEXT NOT NULL,
                        amount      INT NOT NULL)""");
            st.execute("INSERT INTO customers VALUES (1,'An'),(2,'Binh'),(3,'Chi')");
            st.execute("INSERT INTO orders VALUES (10,1,'NEW',100),(11,1,'NEW',200),(12,3,'NEW',300)");
        }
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

    static long scalar(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    /** Chạy sql; trả "OK" hoặc SQLSTATE. */
    static String attempt(Connection c, String sql) {
        try {
            exec(c, sql);
            return "OK";
        } catch (SQLException e) {
            return e.getSQLState();
        }
    }

    static int pid(Connection c) throws SQLException {
        return (int) scalar(c, "SELECT pg_backend_pid()");
    }

    // -------------------------------------------------- 1. conflict matrix

    /**
     * Ma trận xung đột đo thật: T1 giữ mode {held} trên customers id=1, T2 xin mode {req} NOWAIT.
     * true = T2 lấy được ngay, false = 55P03.
     */
    public static Map<String, Map<String, Boolean>> conflictMatrix(DataSource ds) throws SQLException {
        setup(ds);
        Map<String, Map<String, Boolean>> m = new LinkedHashMap<>();
        for (String held : MODES) {
            Map<String, Boolean> row = new LinkedHashMap<>();
            for (String req : MODES) {
                try (Connection t1 = begin(ds); Connection t2 = begin(ds)) {
                    exec(t1, "SELECT * FROM customers WHERE id = 1 " + held);
                    String r = attempt(t2, "SELECT * FROM customers WHERE id = 1 " + req + " NOWAIT");
                    row.put(req, "OK".equals(r));
                    t1.rollback();
                    t2.rollback();
                }
            }
            m.put(held, row);
        }
        return m;
    }

    // ------------------------------------- 2. UPDATE thường vs UPDATE khóa & FK

    public record FkOutcome(String nonKeyUpdateThenChildInsert, String keyUpdateThenChildInsert) {
    }

    /**
     * INSERT vào bảng con phải kiểm tra FK → PG lấy FOR KEY SHARE trên dòng cha.
     * UPDATE cột thường lấy FOR NO KEY UPDATE (không xung đột với KEY SHARE) → INSERT con chạy được.
     * UPDATE cột khóa (PK) lấy FOR UPDATE → INSERT con bị chặn.
     */
    public static FkOutcome updateVsForeignKey(DataSource ds) throws SQLException {
        setup(ds);
        String a;
        String b;
        try (Connection t1 = begin(ds); Connection t2 = begin(ds)) {
            exec(t1, "UPDATE customers SET name = 'Binh 2' WHERE id = 2");
            exec(t2, "SET LOCAL lock_timeout = '300ms'");
            a = attempt(t2, "INSERT INTO orders VALUES (20, 2, 'NEW', 50)");
            t1.rollback();
            t2.rollback();
        }
        try (Connection t1 = begin(ds); Connection t2 = begin(ds)) {
            exec(t1, "UPDATE customers SET id = 200 WHERE id = 2"); // đổi giá trị PK
            exec(t2, "SET LOCAL lock_timeout = '300ms'");
            b = attempt(t2, "INSERT INTO orders VALUES (21, 2, 'NEW', 50)");
            t1.rollback();
            t2.rollback();
        }
        return new FkOutcome(a, b);
    }

    // ------------------------------------------ 3. row lock nằm ở đâu?

    public record StorageOutcome(int rowsLocked, long pgLocksRowsForPid, boolean xmaxIsLockerXid,
                                 String lockerXid) {
    }

    /** Khóa 10.000 dòng: pg_locks không tăng theo số dòng, vì row lock ghi vào xmax của tuple. */
    public static StorageOutcome whereRowLocksLive(DataSource ds, int rows) throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE IF EXISTS jobs");
            st.execute("CREATE TABLE jobs (id BIGINT PRIMARY KEY, status TEXT NOT NULL, processed INT NOT NULL DEFAULT 0)");
            st.execute("INSERT INTO jobs SELECT g, 'PENDING' FROM generate_series(1," + rows + ") g");
        }
        try (Connection t1 = begin(ds); Connection obs = ds.getConnection()) {
            int locked = 0;
            try (Statement st = t1.createStatement(); ResultSet rs = st.executeQuery("SELECT id FROM jobs FOR UPDATE")) {
                while (rs.next()) {
                    locked++;
                }
            }
            String xid = String.valueOf(scalar(t1, "SELECT txid_current()"));
            long locks;
            try (PreparedStatement ps = obs.prepareStatement("SELECT count(*) FROM pg_locks WHERE pid = ?")) {
                ps.setInt(1, pid(t1));
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    locks = rs.getLong(1);
                }
            }
            // xmax của mọi dòng = xid của T1 (đọc từ connection khác vẫn thấy vì xmax là "khóa", không phải "xóa")
            long matching = scalar(obs, "SELECT count(*) FROM jobs WHERE xmax::text = '" + xid + "'");
            t1.rollback();
            return new StorageOutcome(locked, locks, matching == rows, xid);
        }
    }

    // ------------------------------------------------------- 4. lock queue

    public record Waiter(String who, String waitEventType, String waitEvent, List<String> blockedBy) {
    }

    /**
     * T1 giữ FOR UPDATE dòng orders 10. T2 rồi T3 lần lượt UPDATE cùng dòng.
     * Quan sát: ai chờ cái gì, ai chặn ai.
     */
    public static List<Waiter> lockQueue(DataSource ds) throws Exception {
        setup(ds);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Waiter> out = new ArrayList<>();
        try (Connection t1 = begin(ds); Connection t2 = begin(ds); Connection t3 = begin(ds);
             Connection obs = ds.getConnection()) {
            // lấy pid TRƯỚC khi giao connection cho thread khác (1 JDBC connection không dùng song song được)
            int p1 = pid(t1);
            int p2 = pid(t2);
            int p3 = pid(t3);
            exec(t1, "SELECT * FROM orders WHERE id = 10 FOR UPDATE");
            Map<Integer, String> names = Map.of(p1, "T1", p2, "T2", p3, "T3");
            Future<String> f2 = pool.submit(() -> attempt(t2, "UPDATE orders SET amount = amount + 1 WHERE id = 10"));
            waitUntilBlocked(obs, p2);
            Future<String> f3 = pool.submit(() -> attempt(t3, "UPDATE orders SET amount = amount + 1 WHERE id = 10"));
            waitUntilBlocked(obs, p3);
            for (int p : List.of(p2, p3)) {
                try (PreparedStatement ps = obs.prepareStatement(
                        "SELECT wait_event_type, wait_event, pg_blocking_pids(pid) FROM pg_stat_activity WHERE pid = ?")) {
                    ps.setInt(1, p);
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        List<String> by = new ArrayList<>();
                        for (Integer b : (Integer[]) rs.getArray(3).getArray()) {
                            by.add(names.getOrDefault(b, String.valueOf(b)));
                        }
                        out.add(new Waiter(names.get(p), rs.getString(1), rs.getString(2), by));
                    }
                }
            }
            t1.commit();
            f2.get(5, TimeUnit.SECONDS);
            t2.commit();
            f3.get(5, TimeUnit.SECONDS);
            t3.commit();
        } finally {
            pool.shutdownNow();
        }
        return out;
    }

    static void waitUntilBlocked(Connection obs, int pid) throws Exception {
        for (int i = 0; i < 200; i++) {
            try (PreparedStatement ps = obs.prepareStatement(
                    "SELECT cardinality(pg_blocking_pids(?))")) {
                ps.setInt(1, pid);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    if (rs.getInt(1) > 0) {
                        return;
                    }
                }
            }
            Thread.sleep(10);
        }
        throw new IllegalStateException("pid " + pid + " không bị block");
    }

    // ------------------------------------------- 5. NOWAIT vs lock_timeout

    public record WaitPolicy(String policy, String sqlState, long elapsedMs) {
    }

    public static List<WaitPolicy> waitPolicies(DataSource ds) throws SQLException {
        setup(ds);
        List<WaitPolicy> out = new ArrayList<>();
        try (Connection t1 = begin(ds)) {
            exec(t1, "SELECT * FROM orders WHERE id = 10 FOR UPDATE");
            out.add(timed(ds, "NOWAIT", null, "SELECT * FROM orders WHERE id = 10 FOR UPDATE NOWAIT"));
            out.add(timed(ds, "lock_timeout=300ms", "SET LOCAL lock_timeout = '300ms'",
                    "SELECT * FROM orders WHERE id = 10 FOR UPDATE"));
            out.add(timed(ds, "SKIP LOCKED", null,
                    "SELECT * FROM orders WHERE id = 10 FOR UPDATE SKIP LOCKED"));
            t1.rollback();
        }
        return out;
    }

    static WaitPolicy timed(DataSource ds, String name, String pre, String sql) throws SQLException {
        try (Connection t2 = begin(ds)) {
            if (pre != null) {
                exec(t2, pre);
            }
            long t0 = System.nanoTime();
            String state;
            try (Statement st = t2.createStatement(); ResultSet rs = st.executeQuery(sql)) {
                int n = 0;
                while (rs.next()) {
                    n++;
                }
                state = "OK(rows=" + n + ")";
            } catch (SQLException e) {
                state = e.getSQLState();
            }
            long ms = (System.nanoTime() - t0) / 1_000_000;
            t2.rollback();
            return new WaitPolicy(name, state, ms);
        }
    }

    // ------------------------------------------------ 6. FOR UPDATE + JOIN

    public record JoinOutcome(String plainJoinThenUpdateCustomer, String forUpdateOfThenUpdateCustomer,
                              String leftJoinError) {
    }

    public static JoinOutcome joinLocking(DataSource ds) throws SQLException {
        setup(ds);
        String q = "SELECT o.id, c.name FROM orders o JOIN customers c ON c.id = o.customer_id WHERE o.id = 10 ";
        String a;
        String b;
        try (Connection t1 = begin(ds); Connection t2 = begin(ds)) {
            exec(t1, q + "FOR UPDATE");
            a = attempt(t2, "SELECT * FROM customers WHERE id = 1 FOR NO KEY UPDATE NOWAIT");
            t1.rollback();
            t2.rollback();
        }
        try (Connection t1 = begin(ds); Connection t2 = begin(ds)) {
            exec(t1, q + "FOR UPDATE OF o");
            b = attempt(t2, "SELECT * FROM customers WHERE id = 1 FOR NO KEY UPDATE NOWAIT");
            t1.rollback();
            t2.rollback();
        }
        String err;
        try (Connection t1 = begin(ds)) {
            try {
                exec(t1, "SELECT c.id, o.id FROM customers c LEFT JOIN orders o ON o.customer_id = c.id FOR UPDATE");
                err = "OK";
            } catch (SQLException e) {
                err = e.getSQLState() + ": " + e.getMessage().lines().findFirst().orElse("");
            }
            t1.rollback();
        }
        return new JoinOutcome(a, b, err);
    }

    // -------------------------------------------------------- 7. job queue

    public enum ClaimMode { FOR_UPDATE, SKIP_LOCKED }

    public record QueueResult(ClaimMode mode, int workers, int jobs, long elapsedMs, int emptyPolls,
                              long duplicates, long leftover) {
        public double jobsPerSec() {
            return jobs * 1000.0 / Math.max(1, elapsedMs);
        }

        @Override
        public String toString() {
            return String.format("%-11s workers=%d jobs=%d time=%5dms (%6.0f jobs/s) emptyPolls=%d duplicates=%d leftover=%d",
                    mode, workers, jobs, elapsedMs, jobsPerSec(), emptyPolls, duplicates, leftover);
        }
    }

    public static void setupQueue(DataSource ds, int jobs) throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE IF EXISTS jobs");
            st.execute("""
                    CREATE TABLE jobs (
                        id         BIGINT PRIMARY KEY,
                        status     TEXT NOT NULL,
                        processed  INT  NOT NULL DEFAULT 0,
                        worker     TEXT)""");
            // partial index: chỉ chứa job còn chờ → worker luôn tìm "đầu hàng" bằng 1 lần đi xuống B-tree
            st.execute("CREATE INDEX jobs_pending_idx ON jobs (id) WHERE status = 'PENDING'");
            st.execute("INSERT INTO jobs (id, status) SELECT g, 'PENDING' FROM generate_series(1," + jobs + ") g");
            st.execute("ANALYZE jobs");
        }
    }

    /**
     * Mỗi worker lặp: BEGIN → lấy 1 job (giữ row lock) → "xử lý" {workMs} ms → đánh dấu DONE → COMMIT.
     * FOR_UPDATE: mọi worker cùng tranh đầu hàng; sau khi chờ, EPQ kiểm lại WHERE status='PENDING' → có thể ra 0 dòng.
     * SKIP_LOCKED: bỏ qua dòng đang bị khóa, lấy dòng kế tiếp.
     */
    public static QueueResult runQueue(DataSource ds, ClaimMode mode, int workers, int jobs, int workMs)
            throws Exception {
        setupQueue(ds, jobs);
        String claim = "SELECT id FROM jobs WHERE status = 'PENDING' ORDER BY id LIMIT 1 "
                + (mode == ClaimMode.SKIP_LOCKED ? "FOR UPDATE SKIP LOCKED" : "FOR UPDATE");
        AtomicInteger emptyPolls = new AtomicInteger();
        CyclicBarrier start = new CyclicBarrier(workers + 1);
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        try {
            List<Future<?>> fs = new ArrayList<>();
            for (int w = 0; w < workers; w++) {
                String name = "w" + w;
                fs.add(pool.submit(() -> {
                    try (Connection c = ds.getConnection()) {
                        c.setAutoCommit(false);
                        start.await();
                        while (true) {
                            Long id = null;
                            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(claim)) {
                                if (rs.next()) {
                                    id = rs.getLong(1);
                                }
                            }
                            if (id == null) {
                                // hết job thật, hay chỉ là EPQ loại dòng vừa bị worker khác xử lý?
                                long remaining = scalar(c, "SELECT count(*) FROM jobs WHERE status = 'PENDING'");
                                c.commit();
                                if (remaining == 0) {
                                    return null;
                                }
                                emptyPolls.incrementAndGet();
                                continue;
                            }
                            Thread.sleep(workMs); // xử lý job trong lúc giữ row lock
                            try (PreparedStatement ps = c.prepareStatement(
                                    "UPDATE jobs SET status = 'DONE', processed = processed + 1, worker = ? WHERE id = ?")) {
                                ps.setString(1, name);
                                ps.setLong(2, id);
                                ps.executeUpdate();
                            }
                            c.commit();
                        }
                    }
                }));
            }
            start.await();
            long t0 = System.nanoTime();
            for (Future<?> f : fs) {
                f.get(300, TimeUnit.SECONDS);
            }
            long ms = (System.nanoTime() - t0) / 1_000_000;
            try (Connection c = ds.getConnection()) {
                long dup = scalar(c, "SELECT count(*) FROM jobs WHERE processed > 1");
                long left = scalar(c, "SELECT count(*) FROM jobs WHERE processed = 0");
                return new QueueResult(mode, workers, jobs, ms, emptyPolls.get(), dup, left);
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
