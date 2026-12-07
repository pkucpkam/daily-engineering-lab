package lab.database.rowlocks.solutions;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lời giải E7 — chuyển tiền A→B và B→A đồng thời.
 * Khóa theo thứ tự "nguồn rồi đích" → deadlock 40P01. Khóa cả hai bằng 1 câu ORDER BY id → không deadlock.
 */
class LockOrderingSolutionTest {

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
            st.execute("DROP TABLE IF EXISTS account");
            st.execute("CREATE TABLE account (id INT PRIMARY KEY, balance INT NOT NULL)");
            st.execute("INSERT INTO account VALUES (1, 1000), (2, 1000)");
        }
    }

    static String transfer(int from, int to, boolean ordered, CyclicBarrier afterFirstLock) {
        try (Connection c = ds.getConnection()) {
            c.setAutoCommit(false);
            try (Statement st = c.createStatement()) {
                if (ordered) {
                    // khóa cả hai dòng trong 1 câu, theo thứ tự id cố định
                    st.executeQuery("SELECT id FROM account WHERE id IN (" + from + "," + to + ") ORDER BY id FOR UPDATE").close();
                } else {
                    st.executeQuery("SELECT id FROM account WHERE id = " + from + " FOR UPDATE").close();
                    afterFirstLock.await(2, TimeUnit.SECONDS); // đảm bảo cả hai đã giữ dòng "nguồn" của mình
                    st.executeQuery("SELECT id FROM account WHERE id = " + to + " FOR UPDATE").close();
                }
                st.executeUpdate("UPDATE account SET balance = balance - 100 WHERE id = " + from);
                st.executeUpdate("UPDATE account SET balance = balance + 100 WHERE id = " + to);
                c.commit();
                return "OK";
            } catch (SQLException e) {
                c.rollback();
                return e.getSQLState();
            } catch (Exception e) {
                c.rollback();
                return "TIMEOUT";
            }
        } catch (SQLException e) {
            return e.getSQLState();
        }
    }

    static List<String> race(boolean ordered) throws Exception {
        setup();
        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> a = pool.submit(() -> transfer(1, 2, ordered, barrier));
            Future<String> b = pool.submit(() -> transfer(2, 1, ordered, barrier));
            return List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void lockingSourceThenTargetDeadlocks() throws Exception {
        assertThat(race(false)).containsExactlyInAnyOrder("OK", "40P01");
    }

    @Test
    void lockingInIdOrderNeverDeadlocks() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(race(true)).containsExactly("OK", "OK");
        }
    }
}
