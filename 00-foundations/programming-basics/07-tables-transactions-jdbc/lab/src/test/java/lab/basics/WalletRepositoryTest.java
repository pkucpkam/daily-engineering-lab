package lab.basics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WalletRepositoryTest {
    private static EmbeddedPostgres postgres;
    private static DataSource dataSource;
    private WalletRepository wallets;

    @BeforeAll
    static void start() throws Exception {
        postgres = EmbeddedPostgres.start();
        dataSource = postgres.getPostgresDatabase();
    }

    @AfterAll
    static void stop() throws Exception {
        postgres.close();
    }

    @BeforeEach
    void createTable() throws SQLException {
        execute("DROP TABLE IF EXISTS wallet");
        execute("CREATE TABLE wallet (owner text PRIMARY KEY, balance bigint NOT NULL CHECK (balance >= 0))");
        execute("INSERT INTO wallet VALUES ('An', 100), ('Bình', 0)");
        wallets = new WalletRepository(dataSource);
    }

    @Test
    void transferMovesMoney() throws SQLException {
        wallets.transfer("An", "Bình", 30);
        assertThat(wallets.balanceOf("An")).contains(70L);
        assertThat(wallets.balanceOf("Bình")).contains(30L);
    }

    @Test
    void failureInTheMiddleLeavesNothingBehind() throws SQLException {
        assertThatThrownBy(() -> wallets.transfer("An", "không có ai", 30)).isInstanceOf(IllegalArgumentException.class);
        assertThat(wallets.balanceOf("An")).contains(100L);
    }

    @Test
    void withoutTransactionTheMoneyDisappears() throws SQLException {
        assertThatThrownBy(() -> wallets.transferWithoutTransaction("An", "không có ai", 30)).isInstanceOf(IllegalArgumentException.class);
        assertThat(wallets.balanceOf("An")).contains(70L);
        assertThat(wallets.balanceOf("Bình")).contains(0L);
    }

    @Test
    void databaseItselfRefusesANegativeBalance() throws SQLException {
        assertThatThrownBy(() -> wallets.transfer("An", "Bình", 101))
                .isInstanceOf(SQLException.class).hasMessageContaining("wallet_balance_check");
        assertThat(wallets.balanceOf("An")).contains(100L);
    }

    @Test
    void gluingTextIntoSqlLetsTheUserWriteSql() throws SQLException {
        String typed = "x' OR '1'='1";
        assertThat(wallets.balanceOf(typed)).isEmpty();
        assertThat(count("SELECT count(*) FROM wallet WHERE owner = '" + typed + "'")).isEqualTo(2);
    }

    private static void execute(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static long count(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery(sql)) {
            row.next();
            return row.getLong(1);
        }
    }
}
