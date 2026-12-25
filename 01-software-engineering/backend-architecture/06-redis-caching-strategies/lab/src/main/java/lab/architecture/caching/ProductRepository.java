package lab.architecture.caching;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Nguồn sự thật. Đếm số câu đọc để thấy cache che được bao nhiêu tải. */
@Repository
public class ProductRepository {
    private final JdbcTemplate jdbc;
    private final AtomicLong readCount = new AtomicLong();

    ProductRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Product> find(long id) {
        readCount.incrementAndGet();
        List<Product> rows = jdbc.query("""
                SELECT p.id, p.name, p.price, p.version,
                       coalesce(avg(r.stars), 0) AS avg_stars, count(r.stars) AS review_count
                FROM product p LEFT JOIN review r ON r.product_id = p.id
                WHERE p.id = ?
                GROUP BY p.id""",
                (rs, n) -> new Product(rs.getLong("id"), rs.getString("name"), rs.getLong("price"),
                        rs.getLong("version"), rs.getDouble("avg_stars"), rs.getLong("review_count")),
                id);
        return rows.stream().findFirst();
    }

    /** Tăng version ngay trong câu UPDATE: row lock của DB bảo đảm version phản ánh đúng thứ tự ghi. */
    public boolean updatePrice(long id, long newPrice) {
        return jdbc.update("UPDATE product SET price = ?, version = version + 1 WHERE id = ?", newPrice, id) == 1;
    }

    public long currentVersion(long id) {
        return jdbc.queryForObject("SELECT version FROM product WHERE id = ?", Long.class, id);
    }

    public long readCount() {
        return readCount.get();
    }
}
