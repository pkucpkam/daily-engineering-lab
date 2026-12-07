package lab.database.rowlocks.solutions;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lời giải E6/E9 — hàng đợi "claim rồi xử lý NGOÀI transaction" với lease:
 * <ul>
 *   <li>Claim: 1 transaction rất ngắn, UPDATE ... WHERE id IN (SELECT ... FOR UPDATE SKIP LOCKED) RETURNING.</li>
 *   <li>Xử lý: không giữ transaction/row lock → không có "idle in transaction", không giữ connection lâu.</li>
 *   <li>Worker chết giữa chừng: job ở trạng thái RUNNING với lease_until đã hết hạn → worker khác claim lại.</li>
 *   <li>Đảm bảo: at-least-once (job của worker chết có thể chạy 2 lần) → xử lý phải idempotent.</li>
 * </ul>
 */
class LeaseQueueSolutionTest {

    static EmbeddedPostgres pg;
    static DataSource ds;

    static final String CLAIM = """
            UPDATE jobs
               SET status = 'RUNNING', locked_by = ?, lease_until = clock_timestamp() + make_interval(secs => ?),
                   attempts = attempts + 1
             WHERE id IN (
                   SELECT id FROM jobs
                    WHERE status = 'PENDING'
                       OR (status = 'RUNNING' AND lease_until < clock_timestamp())
                    ORDER BY id
                    LIMIT ?
                    FOR UPDATE SKIP LOCKED)
            RETURNING id""";

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
        ds = pg.getPostgresDatabase();
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    static void setup(int jobs) throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE IF EXISTS jobs");
            st.execute("""
                    CREATE TABLE jobs (
                        id          BIGINT PRIMARY KEY,
                        status      TEXT NOT NULL,
                        locked_by   TEXT,
                        lease_until TIMESTAMPTZ,
                        attempts    INT NOT NULL DEFAULT 0,
                        done_count  INT NOT NULL DEFAULT 0)""");
            st.execute("CREATE INDEX jobs_open_idx ON jobs (id) WHERE status IN ('PENDING', 'RUNNING')");
            st.execute("INSERT INTO jobs (id, status) SELECT g, 'PENDING' FROM generate_series(1," + jobs + ") g");
        }
    }

    static List<Long> claim(Connection c, String worker, int batch, double leaseSec) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(CLAIM)) {
            ps.setString(1, worker);
            ps.setDouble(2, leaseSec);
            ps.setInt(3, batch);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getLong(1));
                }
            }
        }
        return ids; // autocommit=true → claim commit ngay, row lock nhả ngay
    }

    static void complete(Connection c, long id, String worker) throws SQLException {
        // chỉ người đang giữ lease mới được đánh dấu DONE (tránh worker "sống lại" ghi đè)
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE jobs SET status = 'DONE', done_count = done_count + 1 WHERE id = ? AND locked_by = ? AND status = 'RUNNING'")) {
            ps.setLong(1, id);
            ps.setString(2, worker);
            ps.executeUpdate();
        }
    }

    static long scalar(String sql) throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    @Test
    void crashedWorkerJobsAreReclaimedAfterLeaseExpires() throws Exception {
        setup(300);
        // worker "crash" claim 10 job với lease 1s rồi biến mất (không complete)
        List<Long> lost;
        try (Connection c = ds.getConnection()) {
            lost = claim(c, "crasher", 10, 1.0);
        }
        assertThat(lost).hasSize(10);

        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Future<Integer>> fs = new ArrayList<>();
        for (int w = 0; w < 4; w++) {
            String name = "w" + w;
            fs.add(pool.submit(() -> {
                int processed = 0;
                int idleRounds = 0;
                try (Connection c = ds.getConnection()) {
                    while (idleRounds < 40) { // tối đa ~2s chờ lease hết hạn
                        List<Long> ids = claim(c, name, 5, 30.0);
                        if (ids.isEmpty()) {
                            idleRounds++;
                            Thread.sleep(50);
                            continue;
                        }
                        idleRounds = 0;
                        for (long id : ids) {
                            Thread.sleep(1); // "xử lý" — KHÔNG trong transaction
                            complete(c, id, name);
                            processed++;
                        }
                    }
                }
                return processed;
            }));
        }
        int total = 0;
        for (Future<Integer> f : fs) {
            total += f.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(total).isEqualTo(300);
        assertThat(scalar("SELECT count(*) FROM jobs WHERE status <> 'DONE'")).isZero();
        assertThat(scalar("SELECT count(*) FROM jobs WHERE done_count <> 1")).isZero();
        // 10 job của crasher đã được claim 2 lần → bằng chứng at-least-once
        assertThat(scalar("SELECT count(*) FROM jobs WHERE attempts = 2")).isEqualTo(10);
        // không còn ai "idle in transaction" giữ row lock
        assertThat(scalar("SELECT count(*) FROM pg_stat_activity WHERE state = 'idle in transaction'")).isZero();
    }

    /** Chạy {healthy} worker tới khi hết job; trả thời gian (ms). hung=true → thêm 1 worker claim rồi treo. */
    static long drain(int jobs, int healthy, boolean hung, double leaseSec) throws Exception {
        setup(jobs);
        Thread hungWorker = null;
        if (hung) {
            hungWorker = new Thread(() -> {
                try (Connection c = ds.getConnection()) {
                    claim(c, "hung", 5, leaseSec);
                    Thread.sleep(60_000); // treo (ví dụ: gateway HTTP không trả lời) — KHÔNG giữ transaction
                } catch (Exception ignored) {
                    // bị interrupt khi test xong
                }
            });
            hungWorker.setDaemon(true);
            hungWorker.start();
            Thread.sleep(100); // để nó claim trước
        }
        ExecutorService pool = Executors.newFixedThreadPool(healthy);
        long t0 = System.nanoTime();
        List<Future<?>> fs = new ArrayList<>();
        for (int w = 0; w < healthy; w++) {
            String name = "w" + w;
            fs.add(pool.submit(() -> {
                try (Connection c = ds.getConnection()) {
                    while (true) {
                        List<Long> ids = claim(c, name, 5, leaseSec);
                        if (ids.isEmpty()) {
                            if (scalar("SELECT count(*) FROM jobs WHERE status <> 'DONE'") == 0) {
                                return null;
                            }
                            Thread.sleep(20); // còn job RUNNING của worker treo → đợi lease hết hạn
                            continue;
                        }
                        for (long id : ids) {
                            Thread.sleep(2);
                            complete(c, id, name);
                        }
                    }
                }
            }));
        }
        for (Future<?> f : fs) {
            f.get(60, TimeUnit.SECONDS);
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        pool.shutdown();
        if (hungWorker != null) {
            hungWorker.interrupt();
        }
        return ms;
    }

    @Test
    void hungWorkerOnlyDelaysItsOwnJobsByOneLease() throws Exception {
        double lease = 0.5;
        long baseline = drain(400, 5, false, lease);
        long withHung = drain(400, 5, true, lease);
        assertThat(scalar("SELECT count(*) FROM jobs WHERE status <> 'DONE'")).isZero();
        // các worker khỏe không bị chặn; chỉ 5 job của worker treo phải đợi thêm tối đa 1 lease
        assertThat(withHung).isLessThan((long) (baseline * 1.25) + (long) (lease * 1000) + 300);
        System.out.printf("[E9] drain 400 jobs, 5 healthy workers: baseline=%dms, with 1 hung worker=%dms (lease=%.1fs)%n",
                baseline, withHung, lease);
    }
}
