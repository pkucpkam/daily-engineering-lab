package lab.database.ssi.solutions;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import lab.database.ssi.WriteSkewLab;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lời giải E9 (FIN-2291): hạn mức chi bị vượt do write skew dạng "INSERT dòng mới".
 * Không có dòng expense nào để FOR UPDATE (dòng gây xung đột chưa tồn tại) → phải khóa dòng cha
 * dept_budget, hoặc dùng SERIALIZABLE (SIRead lock trên page index của (dept_id, month) bắt được INSERT).
 */
class BudgetIncidentSolutionTest {

    static final long LIMIT = 100_000_000L;
    static EmbeddedPostgres pg;
    static DataSource ds;

    enum Mode { ORIGINAL, PARENT_LOCK, SERIALIZABLE }

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
        ds = pg.getPostgresDatabase();
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    static void setup() throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE IF EXISTS expense; DROP TABLE IF EXISTS dept_budget");
            st.execute("CREATE TABLE dept_budget (dept_id TEXT PRIMARY KEY, monthly_limit BIGINT NOT NULL)");
            st.execute("CREATE TABLE expense (id BIGSERIAL PRIMARY KEY, dept_id TEXT NOT NULL, month TEXT NOT NULL,"
                    + " amount BIGINT NOT NULL)");
            st.execute("CREATE INDEX expense_dept_month_idx ON expense (dept_id, month)");
            st.execute("INSERT INTO dept_budget VALUES ('MKT', " + LIMIT + ")");
        }
    }

    /** Logic duyệt chi giữ nguyên như ticket; chỉ thêm khóa dòng cha khi mode = PARENT_LOCK. */
    static boolean approve(Connection c, long amount, Mode mode) throws SQLException {
        String budgetSql = "SELECT monthly_limit FROM dept_budget WHERE dept_id = 'MKT'"
                + (mode == Mode.PARENT_LOCK ? " FOR UPDATE" : "");
        long limit = scalar(c, budgetSql); // khóa dòng cha TRƯỚC khi tính tổng
        long spent = scalar(c, "SELECT coalesce(sum(amount),0) FROM expense WHERE dept_id='MKT' AND month='2026-11'");
        sleep(3); // giả lập xử lý ở app → mở rộng cửa sổ race như job import thật
        if (spent + amount > limit) {
            return false;
        }
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO expense (dept_id, month, amount) VALUES ('MKT', '2026-11', ?)")) {
            ps.setLong(1, amount);
            ps.executeUpdate();
        }
        return true;
    }

    static long runImport(Mode mode) throws Exception {
        setup();
        int threads = 4;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        AtomicInteger retries = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            Future<?>[] fs = new Future<?>[threads];
            for (int t = 0; t < threads; t++) {
                fs[t] = pool.submit(() -> {
                    try (Connection c = ds.getConnection()) {
                        barrier.await();
                        for (int i = 0; i < 50; i++) {
                            long amount = ThreadLocalRandom.current().nextLong(1, 6) * 1_000_000L;
                            int iso = mode == Mode.SERIALIZABLE
                                    ? Connection.TRANSACTION_SERIALIZABLE : Connection.TRANSACTION_READ_COMMITTED;
                            WriteSkewLab.inTx(c, iso, conn -> approve(conn, amount, mode), 30, retries, true);
                        }
                    }
                    return null;
                });
            }
            for (Future<?> f : fs) {
                f.get(120, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        try (Connection c = ds.getConnection()) {
            return scalar(c, "SELECT coalesce(sum(amount),0) FROM expense");
        }
    }

    @Test
    void originalCodeExceedsBudget() throws Exception {
        assertThat(runImport(Mode.ORIGINAL)).isGreaterThan(LIMIT);
    }

    @Test
    void parentRowLockKeepsBudget() throws Exception {
        assertThat(runImport(Mode.PARENT_LOCK)).isLessThanOrEqualTo(LIMIT);
    }

    @Test
    void serializableWithRetryKeepsBudget() throws Exception {
        assertThat(runImport(Mode.SERIALIZABLE)).isLessThanOrEqualTo(LIMIT);
    }

    static long scalar(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
