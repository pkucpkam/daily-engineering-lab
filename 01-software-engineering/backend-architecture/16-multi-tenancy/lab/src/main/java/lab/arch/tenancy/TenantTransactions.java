package lab.arch.tenancy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/** Mọi truy vấn của một tenant đi qua đây, nên không ai phải nhớ gắn tenant vào connection. */
public final class TenantTransactions {
    @FunctionalInterface
    public interface Work<T> {
        T run(Connection connection) throws SQLException;
    }

    private final Connection connection;

    public TenantTransactions(Connection connection) {
        this.connection = connection;
    }

    public <T> T runAs(long tenantId, Work<T> work) throws SQLException {
        connection.setAutoCommit(false);
        try {
            // true = chỉ sống trong transaction này. Trả connection về pool thì tenant tự biến mất.
            try (PreparedStatement statement = connection.prepareStatement("SELECT set_config('app.tenant_id', ?, true)")) {
                statement.setString(1, Long.toString(tenantId));
                statement.execute();
            }
            T result = work.run(connection);
            connection.commit();
            return result;
        } catch (SQLException | RuntimeException failure) {
            connection.rollback();
            throw failure;
        } finally {
            connection.setAutoCommit(true);
        }
    }
}
