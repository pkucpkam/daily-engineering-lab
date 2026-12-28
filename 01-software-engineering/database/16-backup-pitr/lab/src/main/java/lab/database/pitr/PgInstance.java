package lab.database.pitr;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.Map;

/** Một tiến trình PostgreSQL thật chạy trên một thư mục dữ liệu do ta chọn. */
public final class PgInstance implements AutoCloseable {
    private final EmbeddedPostgres postgres;

    private PgInstance(EmbeddedPostgres postgres) {
        this.postgres = postgres;
    }

    public static PgInstance start(Path dataDirectory, Duration maxWait) throws IOException {
        return new PgInstance(EmbeddedPostgres.builder()
                .setDataDirectory(dataDirectory)
                // Mặc định thư viện xóa thư mục dữ liệu; ở đây dữ liệu chính là thứ cần giữ.
                .setCleanDataDirectory(false)
                .setPGStartupWait(maxWait)
                .start());
    }

    /** Ghi vào postgresql.auto.conf, giống việc ALTER SYSTEM làm. Có hiệu lực ở lần khởi động sau. */
    public static void appendConfig(Path dataDirectory, Map<String, String> settings) throws IOException {
        StringBuilder lines = new StringBuilder("\n");
        settings.forEach((name, value) -> lines.append(name).append(" = '")
                // Trong file cấu hình, dấu \\ và ' phải viết hai lần.
                .append(value.replace("\\", "\\\\").replace("'", "''")).append("'\n"));
        Files.writeString(dataDirectory.resolve("postgresql.auto.conf"), lines, StandardOpenOption.APPEND);
    }

    public Connection connect() throws SQLException {
        return postgres.getPostgresDatabase().getConnection();
    }

    public void execute(String sql) throws SQLException {
        try (Connection connection = connect(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    public String queryOne(String sql) throws SQLException {
        try (Connection connection = connect();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            resultSet.next();
            return resultSet.getString(1);
        }
    }

    @Override
    public void close() throws IOException {
        postgres.close();
    }
}
