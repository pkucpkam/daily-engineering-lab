package lab.database.timeout.solutions;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lời giải E8 — "lưới an toàn" phía DB: app mở transaction, khóa dòng, rồi treo (gọi HTTP, GC dài, bug).
 * Không có idle_in_transaction_session_timeout → mọi người khác chờ khóa vô hạn. Có → server giết phiên,
 * khóa được nhả, người chờ chạy tiếp.
 */
class IdleInTransactionGuardSolutionTest {

    static EmbeddedPostgres pg;

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
        try (Connection c = pg.getPostgresDatabase().getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE stock(id int PRIMARY KEY, qty int); INSERT INTO stock VALUES (1, 10)");
            // cấu hình theo ROLE: mọi connection của app đều có lưới an toàn, kể cả code quên đặt
            st.execute("CREATE ROLE app LOGIN; GRANT ALL ON stock TO app");
            st.execute("ALTER ROLE app SET idle_in_transaction_session_timeout = '500ms'");
        }
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    @Test
    void stuckTransactionIsKilledAndLockReleased() throws Exception {
        Connection stuck = pg.getDatabase("app", "postgres").getConnection();
        stuck.setAutoCommit(false);
        try (Statement st = stuck.createStatement()) {
            st.execute("UPDATE stock SET qty = qty - 1 WHERE id = 1"); // giữ row lock, rồi "đi gọi HTTP"
        }
        long t0 = System.nanoTime();
        try (Connection other = pg.getDatabase("app", "postgres").getConnection();
             Statement st = other.createStatement()) {
            st.execute("SET lock_timeout = '5s'");                         // nếu không có lưới an toàn: 55P03 sau 5s
            st.execute("UPDATE stock SET qty = qty - 1 WHERE id = 1");     // chờ khóa → được nhả khi phiên kia bị giết
        }
        long waitedMs = (System.nanoTime() - t0) / 1_000_000;
        System.out.println("[E8] người chờ khóa được chạy sau " + waitedMs + "ms");
        assertThat(waitedMs).isBetween(400L, 3000L);

        SQLException onResume = null;
        try (Statement st = stuck.createStatement()) {
            st.execute("SELECT 1");                                       // app "quay lại" sau khi gọi HTTP xong
        } catch (SQLException e) {
            onResume = e;
        }
        assertThat((Object) onResume).isNotNull();
        assertThat(onResume.getSQLState()).startsWith("08");               // phiên đã bị server đóng
        try (Connection c = pg.getPostgresDatabase().getConnection(); Statement st = c.createStatement();
             var rs = st.executeQuery("SELECT qty FROM stock WHERE id = 1")) {
            rs.next();
            assertThat(rs.getInt(1)).isEqualTo(9);                         // chỉ thay đổi của người thứ hai được commit
        }
    }
}
