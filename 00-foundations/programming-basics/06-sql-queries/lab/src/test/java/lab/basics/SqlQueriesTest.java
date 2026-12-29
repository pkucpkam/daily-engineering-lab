package lab.basics;

import static org.assertj.core.api.Assertions.assertThat;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Chạy từng file trong queries/ trên PostgreSQL thật rồi so kết quả. */
class SqlQueriesTest {
    private static EmbeddedPostgres postgres;
    private static Connection connection;

    @BeforeAll
    static void start() throws Exception {
        postgres = EmbeddedPostgres.start();
        connection = postgres.getPostgresDatabase().getConnection();
        try (Statement statement = connection.createStatement()) {
            statement.execute(Files.readString(Path.of("schema.sql")));
        }
    }

    @AfterAll
    static void stop() throws Exception {
        connection.close();
        postgres.close();
    }

    static Stream<Arguments> expectedRows() {
        return Stream.of(
            Arguments.of(1, List.of("An", "Chi")),
            Arguments.of(2, List.of("Dũng")),
            Arguments.of(3, List.of("10|An", "11|An", "13|Chi")),
            Arguments.of(4, List.of("10|110000", "11|350000", "12|700000", "13|44000")),
            Arguments.of(5, List.of("An|2", "Bình|1", "Chi|1", "Dũng|0")),
            Arguments.of(6, List.of("An|460000")),
            Arguments.of(7, List.of("Bình", "Dũng")),
            Arguments.of(8, List.of("An|11", "Bình|12", "Chi|13")));
    }

    @ParameterizedTest(name = "câu {0}")
    @MethodSource("expectedRows")
    void queryReturnsExpectedRows(int number, List<String> expected) throws Exception {
        String folder = System.getProperty("queries");
        assertThat(rows(Files.readString(Path.of("queries", folder, number + ".sql")))).isEqualTo(expected);
    }

    @Test
    void commonMistakesGiveWrongAnswersWithoutErrors() throws Exception {
        // So sánh với NULL bằng dấu = không bao giờ đúng.
        assertThat(rows("SELECT name FROM customer WHERE city = NULL")).isEmpty();
        // count(*) đếm cả dòng trống mà LEFT JOIN tạo ra: Dũng "có" 1 đơn.
        assertThat(rows("SELECT count(*) FROM customer c LEFT JOIN orders o ON o.customer_id = c.id WHERE c.name = 'Dũng'")).containsExactly("1");
        // Điều kiện trên bảng bên phải đặt ở WHERE làm LEFT JOIN thành JOIN thường.
        assertThat(rows("SELECT DISTINCT c.name FROM customer c LEFT JOIN orders o ON o.customer_id = c.id WHERE o.status = 'PAID'")).hasSize(2);
        // NOT IN với danh sách có NULL: không trả dòng nào.
        assertThat(rows("SELECT name FROM product WHERE id NOT IN (1, NULL)")).isEmpty();
    }

    private static List<String> rows(String sql) throws Exception {
        List<String> rows = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet result = statement.executeQuery(sql)) {
            int columns = result.getMetaData().getColumnCount();
            while (result.next()) {
                StringBuilder row = new StringBuilder(String.valueOf(result.getString(1)));
                for (int column = 2; column <= columns; column++) {
                    row.append('|').append(result.getString(column));
                }
                rows.add(row.toString());
            }
        }
        return rows;
    }
}
