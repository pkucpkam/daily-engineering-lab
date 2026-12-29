package lab.basics;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import javax.sql.DataSource;

/** Mọi câu SQL về ví nằm ở đây; phần còn lại của chương trình không biết SQL. */
public final class WalletRepository {
    private final DataSource dataSource;

    public WalletRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Optional<Long> balanceOf(String owner) throws SQLException {
        // Dấu ? : dữ liệu đi riêng, không bao giờ trở thành một phần của câu lệnh.
        String sql = "SELECT balance FROM wallet WHERE owner = ?";
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, owner);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(row.getLong("balance")) : Optional.empty();
            }
        }
    }

    /** Trừ và cộng nằm trong một transaction: xong cả hai hoặc không gì cả. */
    public void transfer(String from, String to, long amount) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                add(connection, from, -amount);
                add(connection, to, amount);
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    /** Để so sánh: mỗi câu tự commit, nên hỏng ở giữa thì tiền biến mất. */
    void transferWithoutTransaction(String from, String to, long amount) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            add(connection, from, -amount);
            add(connection, to, amount);
        }
    }

    private static void add(Connection connection, String owner, long amount) throws SQLException {
        String sql = "UPDATE wallet SET balance = balance + ? WHERE owner = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, amount);
            statement.setString(2, owner);
            if (statement.executeUpdate() != 1) {
                throw new IllegalArgumentException("Không có ví của " + owner);
            }
        }
    }
}
