package lab.database.ssi.solutions;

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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lời giải E6 — "materialize the conflict": biến xung đột ngầm (2 dòng khác nhau) thành xung đột
 * trên CÙNG 1 dòng bằng cách khóa dòng cha {@code shifts(id)} trước khi đọc/ghi on_call.
 * <p>
 * Bẫy quan trọng được chứng minh ở test thứ 2: dưới REPEATABLE READ, chỉ KHÓA dòng cha (không sửa nó)
 * là KHÔNG đủ — snapshot của T2 đã chụp trước khi chờ lock, nên sau khi được nhả nó vẫn đếm thấy 2.
 */
class MaterializedConflictSolutionTest {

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
            st.execute("DROP TABLE IF EXISTS on_call; DROP TABLE IF EXISTS shifts");
            st.execute("CREATE TABLE shifts (id INT PRIMARY KEY, version INT NOT NULL DEFAULT 0)");
            st.execute("CREATE TABLE on_call (shift_id INT REFERENCES shifts(id), doctor TEXT, on_duty BOOLEAN,"
                    + " PRIMARY KEY (shift_id, doctor))");
            st.execute("INSERT INTO shifts VALUES (1)");
            st.execute("INSERT INTO on_call VALUES (1,'alice',true),(1,'bob',true)");
        }
    }

    /** Một lần "xin nghỉ" có khóa dòng cha. bumpParent=true → sửa luôn dòng cha (version+1). */
    static boolean requestLeave(Connection c, String doctor, boolean bumpParent, CountDownLatch locked)
            throws SQLException, InterruptedException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM shifts WHERE id = 1 FOR UPDATE")) {
            ps.executeQuery().close();
        }
        if (locked != null) {
            locked.countDown();
            awaitBlockedSession(); // giữ lock tới khi tx kia THẬT SỰ xếp hàng; sleep cố định sẽ sai khi máy bận
        }
        int seen;
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT count(*) FROM on_call WHERE shift_id = 1 AND on_duty")) {
            rs.next();
            seen = rs.getInt(1);
        }
        if (seen < 2) {
            return false;
        }
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE on_call SET on_duty = false WHERE shift_id = 1 AND doctor = ?")) {
            ps.setString(1, doctor);
            ps.executeUpdate();
        }
        if (bumpParent) {
            try (Statement st = c.createStatement()) {
                st.executeUpdate("UPDATE shifts SET version = version + 1 WHERE id = 1");
            }
        }
        return true;
    }

    /** Chờ tới khi có một phiên đang đợi lock. */
    static void awaitBlockedSession() throws SQLException, InterruptedException {
        try (Connection observer = ds.getConnection(); Statement st = observer.createStatement()) {
            for (int attempt = 0; attempt < 400; attempt++) {
                try (ResultSet rs = st.executeQuery("SELECT count(*) FROM pg_locks WHERE NOT granted")) {
                    rs.next();
                    if (rs.getInt(1) > 0) {
                        return;
                    }
                }
                Thread.sleep(20);
            }
        }
        throw new IllegalStateException("tx thứ hai không xếp hàng sau 8 giây");
    }

    static String[] race(int isolation, boolean bumpParent) throws Exception {
        setup();
        CountDownLatch t1Locked = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> f1 = pool.submit(() -> runTx(isolation, "alice", bumpParent, t1Locked));
            Future<String> f2 = pool.submit(() -> {
                t1Locked.await();
                return runTx(isolation, "bob", bumpParent, null);
            });
            return new String[]{f1.get(10, TimeUnit.SECONDS), f2.get(10, TimeUnit.SECONDS), String.valueOf(onDuty())};
        } finally {
            pool.shutdownNow();
        }
    }

    static String runTx(int isolation, String doctor, boolean bumpParent, CountDownLatch locked) throws Exception {
        try (Connection c = ds.getConnection()) {
            c.setAutoCommit(false);
            c.setTransactionIsolation(isolation);
            try {
                boolean off = requestLeave(c, doctor, bumpParent, locked);
                c.commit();
                return off ? "OFF" : "REFUSED";
            } catch (SQLException e) {
                c.rollback();
                return e.getSQLState();
            }
        }
    }

    static int onDuty() throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT count(*) FROM on_call WHERE shift_id = 1 AND on_duty")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    @Test
    void readCommittedPlusParentLockIsCorrect() throws Exception {
        String[] r = race(Connection.TRANSACTION_READ_COMMITTED, false);
        // T2 chờ lock dòng cha; khi được nhả, câu count(*) sau đó lấy snapshot MỚI → thấy 1 → từ chối
        assertThat(r).containsExactly("OFF", "REFUSED", "1");
    }

    @Test
    void repeatableReadPlusParentLockOnlyIsStillBroken() throws Exception {
        String[] r = race(Connection.TRANSACTION_REPEATABLE_READ, false);
        // snapshot của T2 chụp ở câu FOR UPDATE (TRƯỚC khi chờ) → đếm vẫn thấy 2 → write skew
        assertThat(r).containsExactly("OFF", "OFF", "0");
    }

    @Test
    void repeatableReadPlusParentUpdateGets40001() throws Exception {
        String[] r = race(Connection.TRANSACTION_REPEATABLE_READ, true);
        // T1 SỬA dòng cha → T2 FOR UPDATE trên dòng đã bị sửa sau snapshot → first-updater-wins → 40001
        assertThat(r).containsExactly("OFF", "40001", "1");
    }
}
