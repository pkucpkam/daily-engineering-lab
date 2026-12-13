package lab.architecture.tx;

import org.springframework.jdbc.core.JdbcTemplate;

/** Truy cập H2 bằng JdbcTemplate — JdbcTemplate tự lấy connection đang gắn với transaction hiện tại (nếu có). */
public class OrderRepository {
    private final JdbcTemplate jdbc;

    public OrderRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        jdbc.execute("CREATE TABLE IF NOT EXISTS orders (id VARCHAR(40) PRIMARY KEY, status VARCHAR(20))");
        jdbc.execute("CREATE TABLE IF NOT EXISTS audit (id IDENTITY PRIMARY KEY, msg VARCHAR(200))");
    }

    public void insertOrder(String id, String status) {
        jdbc.update("INSERT INTO orders(id, status) VALUES (?, ?)", id, status);
    }

    public void updateStatus(String id, String status) {
        jdbc.update("UPDATE orders SET status = ? WHERE id = ?", status, id);
    }

    public void audit(String msg) {
        jdbc.update("INSERT INTO audit(msg) VALUES (?)", msg);
    }

    public int countOrders(String idPrefix) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE id LIKE ?", Integer.class, idPrefix + "%");
    }

    public int countAudit(String msgPrefix) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM audit WHERE msg LIKE ?", Integer.class, msgPrefix + "%");
    }

    public void reset() {
        jdbc.update("DELETE FROM orders");
        jdbc.update("DELETE FROM audit");
    }
}
