package lab.database.partitioning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.YearMonth;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PartitioningTest {
    private static final YearMonth JANUARY = YearMonth.of(2027, 1);
    private static EmbeddedPostgres postgres;
    private static Connection connection;
    private PartitionMaintainer maintainer;

    @BeforeAll
    static void start() throws Exception {
        postgres = EmbeddedPostgres.start();
        connection = postgres.getPostgresDatabase().getConnection();
        execute("SET timezone = 'Asia/Ho_Chi_Minh'");
    }

    @AfterAll
    static void stop() throws Exception {
        connection.close();
        postgres.close();
    }

    /** Sáu tháng, mỗi tháng 20.000 sự kiện. */
    @BeforeEach
    void createTable() throws SQLException {
        // Partition đã gỡ không còn là con của bảng cha, nên phải xóa riêng.
        execute("DROP TABLE IF EXISTS payment_event, plain_event, payment_event_2027_01, payment_event_2027_02 CASCADE");
        execute("""
                CREATE TABLE payment_event (
                  id bigint GENERATED ALWAYS AS IDENTITY, order_id bigint NOT NULL,
                  payload text NOT NULL, created_at timestamptz NOT NULL,
                  PRIMARY KEY (id, created_at)) PARTITION BY RANGE (created_at)""");
        maintainer = new PartitionMaintainer(connection);
        maintainer.ensureMonths(JANUARY, 6);
        execute("""
                INSERT INTO payment_event (order_id, payload, created_at)
                SELECT n, repeat('x', 100), '2027-01-01+07'::timestamptz + make_interval(months => n % 6, secs => n)
                FROM generate_series(1, 120000) n""");
        execute("ANALYZE payment_event");
    }

    @Test
    void conditionOnKeyReadsOnePartition() throws SQLException {
        String byRange = explain("created_at >= '2027-03-01+07' AND created_at < '2027-04-01+07'");
        String byOrder = explain("order_id = 42");
        String byFunction = explain("date_trunc('month', created_at) = '2027-03-01+07'");
        System.out.printf("PARTITIONS READ  range=%d  order_id=%d  date_trunc=%d%n",
                scans(byRange), scans(byOrder), scans(byFunction));

        assertThat(scans(byRange)).isEqualTo(1);
        assertThat(scans(byOrder)).isEqualTo(6);
        assertThat(scans(byFunction)).isEqualTo(6);
    }

    @Test
    void uniqueKeyMustContainPartitionKey() throws SQLException {
        assertThatThrownBy(() -> execute("CREATE UNIQUE INDEX ON payment_event (order_id)"))
                .isInstanceOf(SQLException.class).hasMessageContaining("must include all partitioning columns");

        // Thêm khóa partition vào thì tạo được, nhưng luật "một đơn một sự kiện" đã mất.
        execute("CREATE UNIQUE INDEX ON payment_event (order_id, created_at)");
        insertOrder(999_999, "2027-01-15+07");
        insertOrder(999_999, "2027-02-15+07");
        assertThat(number("SELECT count(*) FROM payment_event WHERE order_id = 999999")).isEqualTo(2);
    }

    @Test
    void deletingKeepsDiskButDetachingReleasesIt() throws SQLException {
        execute("CREATE TABLE plain_event AS SELECT * FROM payment_event");
        execute("CREATE INDEX ON plain_event (created_at)");
        long plainBefore = number("SELECT pg_total_relation_size('plain_event')");
        long started = System.nanoTime();
        execute("DELETE FROM plain_event WHERE created_at < '2027-02-01+07'");
        long deleteMillis = (System.nanoTime() - started) / 1_000_000;
        execute("VACUUM plain_event");
        long plainAfter = number("SELECT pg_total_relation_size('plain_event')");

        started = System.nanoTime();
        assertThat(maintainer.detachBefore(JANUARY.plusMonths(1))).containsExactly("payment_event_2027_01");
        execute("DROP TABLE payment_event_2027_01");
        long dropMillis = (System.nanoTime() - started) / 1_000_000;

        System.out.printf("REMOVE 1 MONTH  delete=%d ms, size %d -> %d kB   detach+drop=%d ms%n",
                deleteMillis, plainBefore / 1024, plainAfter / 1024, dropMillis);
        assertThat(plainAfter).isGreaterThan(plainBefore * 9 / 10);
        assertThat(number("SELECT count(*) FROM payment_event")).isEqualTo(100_000);
    }

    @Test
    void missingPartitionRejectsWrites() {
        assertThatThrownBy(() -> insertOrder(1, "2027-07-01+07"))
                .isInstanceOf(SQLException.class).hasMessageContaining("no partition of relation");
    }

    @Test
    void defaultPartitionBlocksCreatingTheRealOne() throws SQLException {
        execute("CREATE TABLE payment_event_other PARTITION OF payment_event DEFAULT");
        insertOrder(1, "2027-07-01+07");

        assertThatThrownBy(() -> maintainer.ensureMonths(YearMonth.of(2027, 7), 1))
                .isInstanceOf(SQLException.class).hasMessageContaining("would be violated by some row");
        assertThatThrownBy(() -> maintainer.detachBefore(JANUARY.plusMonths(1)))
                .isInstanceOf(SQLException.class).hasMessageContaining("default partition");
    }

    @Test
    void maintenanceCanBeRepeated() throws SQLException {
        maintainer.ensureMonths(JANUARY, 9);
        maintainer.ensureMonths(JANUARY, 9);
        maintainer.detachBefore(YearMonth.of(2027, 3));
        assertThat(maintainer.detachBefore(YearMonth.of(2027, 3))).isEmpty();
        assertThat(maintainer.attachedPartitions()).hasSize(7).first().isEqualTo("payment_event_2027_03");
    }

    private static void insertOrder(long orderId, String createdAt) throws SQLException {
        execute("INSERT INTO payment_event (order_id, payload, created_at) VALUES (%d, 'x', '%s')".formatted(orderId, createdAt));
    }

    private static String explain(String condition) throws SQLException {
        StringBuilder plan = new StringBuilder();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("EXPLAIN SELECT count(*) FROM payment_event WHERE " + condition)) {
            while (rows.next()) {
                plan.append(rows.getString(1)).append('\n');
            }
        }
        return plan.toString();
    }

    private static long scans(String plan) {
        return plan.lines().filter(line -> line.contains("Scan") && line.contains(" on payment_event_")).count();
    }

    private static long number(String sql) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet row = statement.executeQuery(sql)) {
            row.next();
            return row.getLong(1);
        }
    }

    private static void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
