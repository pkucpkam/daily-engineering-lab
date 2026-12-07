package lab.database.advisory.solutions;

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
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lời giải E7 — cấp số hóa đơn tuần tự THEO KHÁCH HÀNG: next = max(no) + 1.
 * Không có dòng nào để FOR UPDATE khi khách chưa có hóa đơn nào → dùng advisory xact lock theo khóa
 * "invoice:{customerId}". Khóa 2-int (namespace, id) tránh va chạm hash giữa các loại tài nguyên.
 */
class PerKeyMutexSolutionTest {

    static final int NS_INVOICE = 1001; // namespace của loại tài nguyên "invoice"
    static EmbeddedPostgres pg;
    static DataSource ds;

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
            st.execute("DROP TABLE IF EXISTS invoice");
            // cố ý KHÔNG có UNIQUE(customer_id, no) để thấy trùng số khi không khóa
            st.execute("CREATE TABLE invoice (id BIGSERIAL PRIMARY KEY, customer_id INT NOT NULL, no INT NOT NULL)");
        }
    }

    static void issue(Connection c, int customerId, boolean lock) throws SQLException {
        c.setAutoCommit(false);
        try {
            if (lock) {
                try (PreparedStatement ps = c.prepareStatement("SELECT pg_advisory_xact_lock(?, ?)")) {
                    ps.setInt(1, NS_INVOICE);
                    ps.setInt(2, customerId);
                    ps.executeQuery().close();
                }
            }
            int next;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT coalesce(max(no), 0) + 1 FROM invoice WHERE customer_id = ?")) {
                ps.setInt(1, customerId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    next = rs.getInt(1);
                }
            }
            Thread.sleep(2); // xử lý ở app → mở rộng cửa sổ race
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO invoice (customer_id, no) VALUES (?, ?)")) {
                ps.setInt(1, customerId);
                ps.setInt(2, next);
                ps.executeUpdate();
            }
            c.commit(); // xact lock tự nhả
        } catch (InterruptedException e) {
            c.rollback();
            Thread.currentThread().interrupt();
        }
    }

    static long duplicates(boolean lock) throws Exception {
        setup();
        int threads = 6;
        CyclicBarrier barrier = new CyclicBarrier(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> fs = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                fs.add(pool.submit(() -> {
                    try (Connection c = ds.getConnection()) {
                        barrier.await();
                        for (int i = 0; i < 30; i++) {
                            issue(c, 1 + (i % 3), lock); // 3 khách hàng
                        }
                    }
                    return null;
                }));
            }
            for (Future<?> f : fs) {
                f.get(60, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        try (Connection c = ds.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT count(*) FROM (SELECT customer_id, no FROM invoice GROUP BY 1, 2 HAVING count(*) > 1) d")) {
            rs.next();
            return rs.getLong(1);
        }
    }

    @Test
    void withoutLockNumbersCollide() throws Exception {
        assertThat(duplicates(false)).isPositive();
    }

    @Test
    void perCustomerAdvisoryLockGivesGaplessUniqueNumbers() throws Exception {
        assertThat(duplicates(true)).isZero();
        try (Connection c = ds.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT bool_and(cnt = mx) FROM (SELECT customer_id, count(*) cnt, max(no) mx FROM invoice GROUP BY 1) s")) {
            rs.next();
            assertThat(rs.getBoolean(1)).isTrue(); // không có lỗ hổng: 1..N liên tục cho mỗi khách
        }
    }
}
