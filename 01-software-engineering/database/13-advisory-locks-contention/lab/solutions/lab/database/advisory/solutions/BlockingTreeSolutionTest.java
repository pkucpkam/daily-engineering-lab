package lab.database.advisory.solutions;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import lab.database.advisory.AdvisoryLocksLab;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lời giải E6 — hai chuỗi blocking độc lập (row lock và advisory lock), tìm đúng 2 gốc bằng
 * BLOCKING_TREE_SQL, rồi tự động terminate gốc nào "idle in transaction" quá ngưỡng.
 */
class BlockingTreeSolutionTest {

    static EmbeddedPostgres pg;
    static DataSource ds;

    /** Chỉ kết thúc gốc đang idle in transaction lâu hơn ngưỡng — KHÔNG đụng vào gốc đang active. */
    static final String TERMINATE_IDLE_ROOTS = """
            WITH RECURSIVE edges AS (
                SELECT a.pid, b.blocker FROM pg_stat_activity a
                CROSS JOIN LATERAL unnest(pg_blocking_pids(a.pid)) AS b(blocker)
            ), roots AS (
                SELECT DISTINCT blocker AS pid FROM edges WHERE blocker NOT IN (SELECT pid FROM edges)
            )
            SELECT r.pid, pg_terminate_backend(r.pid) AS terminated
            FROM roots r JOIN pg_stat_activity s ON s.pid = r.pid
            WHERE s.state = 'idle in transaction'
              AND now() - s.state_change > make_interval(secs => ?)""";

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
        ds = pg.getPostgresDatabase();
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    static void exec(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute(sql);
        }
    }

    /** Chờ theo điều kiện thay vì đoán thời gian: test vẫn đúng khi máy đang bận. */
    static void awaitCount(String sql, int expected) throws SQLException, InterruptedException {
        int seen = -1;
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            for (int attempt = 0; attempt < 250; attempt++) {
                try (ResultSet rs = st.executeQuery(sql)) {
                    rs.next();
                    seen = rs.getInt(1);
                }
                if (seen >= expected) {
                    return;
                }
                Thread.sleep(20);
            }
        }
        throw new IllegalStateException("cần " + expected + ", mới thấy " + seen + ": " + sql);
    }

    @Test
    void findsBothRootsAndTerminatesOnlyTheIdleOne() throws Exception {
        try (Connection c = ds.getConnection()) {
            exec(c, "DROP TABLE IF EXISTS t; CREATE TABLE t (id INT PRIMARY KEY, v INT); INSERT INTO t VALUES (1, 0)");
        }
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Connection> all = new ArrayList<>();
        try {
            // Chuỗi A: rootA (idle in transaction, giữ row lock) ← 2 UPDATE
            Connection rootA = ds.getConnection();
            all.add(rootA);
            rootA.setAutoCommit(false);
            exec(rootA, "SELECT * FROM t WHERE id = 1 FOR UPDATE");
            // Chuỗi B: rootB (ĐANG CHẠY câu lệnh dài, giữ advisory lock) ← 2 phiên chờ advisory lock
            Connection rootB = ds.getConnection();
            all.add(rootB);
            Future<?> busy = pool.submit(() -> {
                exec(rootB, "SELECT pg_advisory_lock(7), pg_sleep(6), pg_advisory_unlock(7)");
                return null;
            });
            // chờ rootB cầm được advisory lock rồi mới cho phiên khác xếp hàng
            awaitCount("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND granted", 1);

            List<Future<?>> waiters = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Connection w = ds.getConnection();
                all.add(w);
                waiters.add(pool.submit(() -> {
                    exec(w, "UPDATE t SET v = v + 1 WHERE id = 1");
                    return null;
                }));
            }
            for (int i = 0; i < 2; i++) {
                Connection w = ds.getConnection();
                all.add(w);
                // dùng thread riêng (pool chỉ 4) — advisory waiters
                Thread th = new Thread(() -> {
                    try {
                        exec(w, "SELECT pg_advisory_lock(7); SELECT pg_advisory_unlock(7)");
                    } catch (SQLException ignored) {
                        // bỏ qua
                    }
                });
                th.start();
            }
            awaitCount("SELECT count(DISTINCT pid) FROM pg_locks WHERE NOT granted", 4);
            Thread.sleep(400); // rootA phải nằm yên lâu hơn ngưỡng 0,3 giây của TERMINATE_IDLE_ROOTS

            Map<Integer, Integer> roots = new HashMap<>();
            try (Connection obs = ds.getConnection(); Statement st = obs.createStatement();
                 ResultSet rs = st.executeQuery(AdvisoryLocksLab.BLOCKING_TREE_SQL)) {
                while (rs.next()) {
                    roots.put(rs.getInt("root"), rs.getInt("blocked_total"));
                }
            }
            assertThat(roots).hasSize(2);
            assertThat(roots.values()).containsOnly(2);

            int terminated = 0;
            try (Connection obs = ds.getConnection();
                 var ps = obs.prepareStatement(TERMINATE_IDLE_ROOTS)) {
                ps.setDouble(1, 0.3);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        terminated++;
                    }
                }
            }
            assertThat(terminated).isEqualTo(1); // chỉ rootA; rootB đang active nên không bị đụng
            for (Future<?> f : waiters) {
                f.get(5, TimeUnit.SECONDS); // 2 UPDATE chạy tiếp ngay sau khi rootA bị kết thúc
            }
            busy.get(10, TimeUnit.SECONDS);
        } finally {
            for (Connection c : all) {
                try {
                    c.close();
                } catch (SQLException ignored) {
                    // connection của rootA đã bị server đóng
                }
            }
            pool.shutdownNow();
        }
    }
}
