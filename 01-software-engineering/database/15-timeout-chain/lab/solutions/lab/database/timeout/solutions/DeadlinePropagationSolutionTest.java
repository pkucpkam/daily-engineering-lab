package lab.database.timeout.solutions;

import com.zaxxer.hikari.HikariDataSource;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import lab.database.timeout.TimeoutLab;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Lời giải E7 — truyền deadline của request xuống DB: statement_timeout của transaction = thời gian CÒN LẠI
 * của request (trừ biên an toàn), không phải một hằng số. Hết ngân sách → không gọi DB nữa.
 */
class DeadlinePropagationSolutionTest {

    static EmbeddedPostgres pg;

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    static final class DeadlineExceeded extends RuntimeException {
        DeadlineExceeded(String m) {
            super(m);
        }
    }

    interface TxWork<T> {
        T run(Connection c) throws SQLException;
    }

    /** Biên an toàn: thời gian để trả lỗi, rollback, ghi response. */
    static final long MARGIN_MS = 100;

    static <T> T withDeadline(DataSource ds, long deadlineNanos, TxWork<T> work) throws SQLException {
        long remainingMs = TimeUnit.NANOSECONDS.toMillis(deadlineNanos - System.nanoTime()) - MARGIN_MS;
        if (remainingMs <= 0) {
            throw new DeadlineExceeded("ngân sách đã hết trước khi gọi DB — không gọi nữa");
        }
        try (Connection c = ds.getConnection()) {
            c.setAutoCommit(false);
            try (Statement st = c.createStatement()) {
                st.execute("SET LOCAL statement_timeout = " + remainingMs); // chỉ sống trong transaction này
                T r = work.run(c);
                c.commit();
                return r;
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }

    @Test
    void dbCallGetsOnlyTheRemainingBudget() throws Exception {
        try (HikariDataSource ds = TimeoutLab.pool(pg, 2, 250, 0)) {
            long start = System.nanoTime();
            long deadline = start + TimeUnit.MILLISECONDS.toNanos(1000); // request budget 1s
            Thread.sleep(600);                                          // bước trước (gọi service khác) đã ăn 600ms
            assertThatThrownBy(() -> withDeadline(ds, deadline, c -> {
                try (Statement st = c.createStatement()) {
                    return st.execute("SELECT pg_sleep(2)");             // query chậm bất thường
                }
            })).isInstanceOf(SQLException.class)
                    .satisfies(e -> assertThat(((SQLException) e).getSQLState()).isEqualTo("57014"));
            long total = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            System.out.println("[E7] total request time = " + total + "ms (budget 1000ms)");
            assertThat(total).isLessThan(1000);                          // trả lời TRƯỚC khi client bỏ đi
            assertThat(TimeoutLab.activeAppQueries(pg)).isZero();        // không có query "ma"
        }
    }

    @Test
    void exhaustedBudgetNeverTouchesTheDatabase() throws Exception {
        try (HikariDataSource ds = TimeoutLab.pool(pg, 2, 250, 0)) {
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(50);
            assertThatThrownBy(() -> withDeadline(ds, deadline, c -> {
                throw new AssertionError("không được chạy");
            })).isInstanceOf(DeadlineExceeded.class);
        }
    }

    @Test
    void setLocalDoesNotLeakIntoThePooledConnection() throws Exception {
        try (HikariDataSource ds = TimeoutLab.pool(pg, 1, 250, 0)) {     // 1 connection → chắc chắn dùng lại
            withDeadline(ds, System.nanoTime() + TimeUnit.SECONDS.toNanos(1), c -> null);
            try (Connection c = ds.getConnection(); Statement st = c.createStatement();
                 var rs = st.executeQuery("SHOW statement_timeout")) {
                rs.next();
                assertThat(rs.getString(1)).isEqualTo("0");               // SET LOCAL hết hiệu lực sau commit
            }
        }
    }
}
