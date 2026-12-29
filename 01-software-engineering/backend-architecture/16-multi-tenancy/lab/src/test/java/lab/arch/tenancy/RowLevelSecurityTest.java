package lab.arch.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RowLevelSecurityTest {
    private static final long ACME = 1;
    private static final long GLOBEX = 2;
    private static final String COUNT = "SELECT count(*) FROM invoice";
    private static EmbeddedPostgres postgres;
    private Connection owner;
    private Connection pooled;

    @BeforeAll
    static void start() throws Exception {
        postgres = EmbeddedPostgres.start();
    }

    @AfterAll
    static void stop() throws Exception {
        postgres.close();
    }

    /** ACME có 3 hóa đơn, GLOBEX có 5. */
    @BeforeEach
    void createSchema() throws SQLException {
        owner = postgres.getPostgresDatabase().getConnection();
        execute(owner, "DROP TABLE IF EXISTS invoice");
        execute(owner, "DROP ROLE IF EXISTS app_user");
        execute(owner, "CREATE ROLE app_user LOGIN");
        execute(owner, """
                CREATE TABLE invoice (id bigint GENERATED ALWAYS AS IDENTITY, tenant_id bigint NOT NULL,
                  amount bigint NOT NULL, PRIMARY KEY (tenant_id, id))""");
        execute(owner, "INSERT INTO invoice (tenant_id, amount) SELECT CASE WHEN n <= 3 THEN 1 ELSE 2 END, n FROM generate_series(1, 8) n");
        execute(owner, "GRANT SELECT, INSERT ON invoice TO app_user");
        execute(owner, "ALTER TABLE invoice ENABLE ROW LEVEL SECURITY");
        // NULLIF: sau khi transaction kết thúc, biến tự đặt trở về chuỗi rỗng chứ không phải NULL.
        execute(owner, """
                CREATE POLICY tenant_isolation ON invoice
                USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::bigint)""");
        pooled = postgres.getDatabase("app_user", "postgres").getConnection();
    }

    @AfterEach
    void close() throws SQLException {
        pooled.close();
        owner.close();
    }

    @Test
    void forgottenWhereStillReturnsOnlyOwnRows() throws SQLException {
        assertThat(countAs(ACME)).isEqualTo(3);
        assertThat(countAs(GLOBEX)).isEqualTo(5);
    }

    @Test
    void writingForAnotherTenantIsRejected() {
        assertThatThrownBy(() -> new TenantTransactions(pooled).runAs(ACME, connection -> {
            execute(connection, "INSERT INTO invoice (tenant_id, amount) VALUES (2, 100)");
            return null;
        })).isInstanceOf(SQLException.class).hasMessageContaining("row-level security policy");
    }

    @Test
    void withoutTenantNothingIsVisible() throws SQLException {
        assertThat(number(pooled, COUNT)).isZero();
        countAs(ACME);
        assertThat(number(pooled, COUNT)).isZero();
    }

    @Test
    void sessionSettingLeaksToNextRequest() throws SQLException {
        execute(pooled, "SET app.tenant_id = '1'");
        assertThat(number(pooled, COUNT)).isEqualTo(3);
        // Request sau mượn đúng connection này và quên đặt tenant: thấy dữ liệu của ACME.
        assertThat(number(pooled, COUNT)).isEqualTo(3);
    }

    @Test
    void customSettingBecomesEmptyStringAfterTransaction() throws SQLException {
        assertThat(text(pooled, "SELECT current_setting('app.tenant_id', true)")).isNull();
        countAs(ACME);
        assertThat(text(pooled, "SELECT current_setting('app.tenant_id', true)")).isEmpty();
    }

    @Test
    void superuserIgnoresThePolicy() throws SQLException {
        assertThat(number(owner, COUNT)).isEqualTo(8);
        execute(owner, "ALTER TABLE invoice FORCE ROW LEVEL SECURITY");
        assertThat(number(owner, COUNT)).isEqualTo(8);
    }

    private long countAs(long tenantId) throws SQLException {
        return new TenantTransactions(pooled).runAs(tenantId, connection -> number(connection, COUNT));
    }

    private static long number(Connection connection, String sql) throws SQLException {
        return Long.parseLong(text(connection, sql));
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
