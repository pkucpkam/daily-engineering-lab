package lab.database.pool.solutions;

import com.zaxxer.hikari.HikariDataSource;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import lab.database.pool.PoolLab;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lời giải E7 — DAO kiểu Java 7 (không try-with-resources, đúng như code legacy JDK 6/7 cũ) nhưng không rò:
 * mọi đường thoát (return sớm, exception) đều đi qua finally đóng ResultSet → Statement → Connection.
 */
class LeakFreeDaoSolutionTest {

    static EmbeddedPostgres pg;

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    /** Cú pháp tương thích Java 6/7 (cố ý không dùng try-with-resources để minh họa pattern finally). */
    static Integer findDiscount(DataSource ds, int customerId) throws SQLException {
        Connection c = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            c = ds.getConnection();
            ps = c.prepareStatement("SELECT CASE WHEN ? % 2 = 0 THEN 10 ELSE NULL END");
            ps.setInt(1, customerId);
            rs = ps.executeQuery();
            if (customerId == 13) {
                throw new SQLException("simulated failure"); // exception — vẫn đi qua finally
            }
            if (!rs.next()) {
                return null;            // return sớm — vẫn đi qua finally
            }
            int v = rs.getInt(1);
            if (rs.wasNull()) {
                return null;            // return sớm — vẫn đi qua finally
            }
            return v;
        } finally {
            closeQuietly(rs);
            closeQuietly(ps);
            closeQuietly(c);            // đóng connection CUỐI CÙNG = trả về pool
        }
    }

    static void closeQuietly(AutoCloseable r) {
        if (r != null) {
            try {
                r.close();
            } catch (Exception ignored) {
                // log ở code thật; không để lỗi close che lỗi gốc
            }
        }
    }

    @Test
    void thousandCallsWithEarlyReturnsAndExceptionsLeakNothing() throws Exception {
        try (HikariDataSource ds = PoolLab.pool(pg, 3, 500, 2000)) {
            int errors = 0;
            for (int i = 0; i < 1000; i++) {
                try {
                    findDiscount(ds, i % 20);
                } catch (SQLException e) {
                    errors++;
                }
            }
            assertThat(errors).isEqualTo(50); // i % 20 == 13 → 50 lần
            assertThat(ds.getHikariPoolMXBean().getActiveConnections()).isZero();
            assertThat(ds.getHikariPoolMXBean().getIdleConnections())
                    .isEqualTo(ds.getHikariPoolMXBean().getTotalConnections()); // mọi connection đã về pool
        }
    }
}
