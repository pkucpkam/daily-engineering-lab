package lab.incident;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** SPOILER: đọc code này sau khi đã tự điều tra bằng thư mục evidence. */
@Timeout(60)
class FrozenTableTest {
    private static final String READ_ORDER = "SELECT count(*) FROM orders";
    private static final String ADD_COLUMN = "ALTER TABLE orders ADD COLUMN channel text";
    private final ExecutorService workers = Executors.newCachedThreadPool();
    private EmbeddedPostgres postgres;
    private Connection forgotten;
    private Connection monitor;

    @BeforeEach
    void openForgottenTransaction() throws Exception {
        postgres = EmbeddedPostgres.start();
        monitor = connect();
        execute(monitor, "CREATE TABLE orders AS SELECT n AS id FROM generate_series(1, 1000) n");
        forgotten = connect();
        forgotten.setAutoCommit(false);
        execute(forgotten, READ_ORDER);   // đọc xong từ lâu, nhưng không commit
    }

    @AfterEach
    void stop() throws Exception {
        workers.shutdownNow();
        postgres.close();
    }

    @Test
    void waitingMigrationBlocksPlainReads() throws Exception {
        Future<?> migration = inBackground(ADD_COLUMN);
        awaitWaiting(1);
        Future<?> customerRead = inBackground(READ_ORDER);
        awaitWaiting(2);

        System.out.println("BLOCKED:");
        try (Statement statement = monitor.createStatement(); ResultSet row = statement.executeQuery("""
                SELECT pid, pg_blocking_pids(pid)::text, state, left(query, 45) FROM pg_stat_activity
                WHERE datname = 'postgres' AND pid <> pg_backend_pid() AND backend_type = 'client backend' ORDER BY backend_start""")) {
            while (row.next()) {
                System.out.printf("  pid=%s blocked_by=%s state=%s  %s%n", row.getString(1), row.getString(2), row.getString(3), row.getString(4));
            }
        }
        assertThat(migration.isDone()).isFalse();
        assertThat(customerRead.isDone()).isFalse();

        forgotten.rollback();
        migration.get();
        customerRead.get();
    }

    @Test
    void lockTimeoutGivesUpAndReadsContinue() throws Exception {
        try (Connection migration = connect()) {
            execute(migration, "SET lock_timeout = '500ms'");
            assertThatThrownBy(() -> execute(migration, ADD_COLUMN))
                    .isInstanceOf(SQLException.class).hasMessageContaining("lock timeout");
            inBackground(READ_ORDER).get();

            forgotten.rollback();
            execute(migration, ADD_COLUMN);
        }
    }

    private Future<?> inBackground(String sql) {
        return workers.submit(() -> {
            try (Connection connection = connect()) {
                execute(connection, sql);
            }
            return null;
        });
    }

    private void awaitWaiting(int expected) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (System.nanoTime() < deadline) {
            try (Statement statement = monitor.createStatement();
                 ResultSet row = statement.executeQuery("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'")) {
                row.next();
                if (row.getInt(1) == expected) {
                    return;
                }
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Không thấy " + expected + " phiên chờ khóa");
    }

    private Connection connect() throws SQLException {
        return postgres.getPostgresDatabase().getConnection();
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
