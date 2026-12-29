package lab.incident;

import static org.assertj.core.api.Assertions.assertThat;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.Test;

/** SPOILER: đọc code này sau khi đã tự điều tra bằng thư mục evidence. */
class DiskGrowthTest {
    private static final String WAL_MB = "SELECT sum(size) / 1024 / 1024 FROM pg_ls_waldir()";

    @Test
    void abandonedSlotKeepsWalUntilItIsDropped() throws Exception {
        try (EmbeddedPostgres postgres = start("-1"); Connection connection = postgres.getPostgresDatabase().getConnection()) {
            createAbandonedSlot(connection);
            long before = number(connection, WAL_MB);
            writeWal(connection);
            long withSlot = number(connection, WAL_MB);

            execute(connection, "SELECT pg_drop_replication_slot('debezium_orders')");
            execute(connection, "CHECKPOINT");
            long afterDrop = number(connection, WAL_MB);

            System.out.printf("NO LIMIT    pg_wal: start=%d MB  after writes=%d MB  after dropping slot=%d MB%n", before, withSlot, afterDrop);
            assertThat(withSlot).isGreaterThan(300);
            assertThat(afterDrop).isLessThan(withSlot / 2);
        }
    }

    @Test
    void limitSacrificesTheSlotInsteadOfTheDatabase() throws Exception {
        try (EmbeddedPostgres postgres = start("64MB"); Connection connection = postgres.getPostgresDatabase().getConnection()) {
            createAbandonedSlot(connection);
            writeWal(connection);
            long withSlot = number(connection, WAL_MB);
            String status = text(connection, "SELECT wal_status FROM pg_replication_slots");

            System.out.printf("LIMIT 64MB  pg_wal after writes=%d MB  slot wal_status=%s%n", withSlot, status);
            assertThat(status).isEqualTo("lost");
            assertThat(withSlot).isLessThan(250);
        }
    }

    private static EmbeddedPostgres start(String slotLimit) throws Exception {
        return EmbeddedPostgres.builder()
                .setServerConfig("wal_level", "logical")
                .setServerConfig("max_wal_size", "64MB")
                .setServerConfig("min_wal_size", "32MB")
                .setServerConfig("max_slot_wal_keep_size", slotLimit)
                .start();
    }

    private static void createAbandonedSlot(Connection connection) throws SQLException {
        execute(connection, "CREATE TABLE orders (id bigint GENERATED ALWAYS AS IDENTITY, note text)");
        execute(connection, "SELECT pg_create_logical_replication_slot('debezium_orders', 'pgoutput')");
    }

    /** Bảng luôn nhỏ, chỉ WAL là lớn: mỗi vòng ghi rồi xóa sạch. */
    private static void writeWal(Connection connection) throws SQLException {
        for (int round = 0; round < 10; round++) {
            execute(connection, "INSERT INTO orders (note) SELECT repeat('x', 1000) FROM generate_series(1, 40000)");
            execute(connection, "TRUNCATE orders");
            execute(connection, "CHECKPOINT");
        }
    }

    private static long number(Connection connection, String sql) throws SQLException {
        return Long.parseLong(text(connection, sql).split("\\.")[0]);
    }

    private static String text(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet row = statement.executeQuery(sql)) {
            row.next();
            return row.getString(1);
        }
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
