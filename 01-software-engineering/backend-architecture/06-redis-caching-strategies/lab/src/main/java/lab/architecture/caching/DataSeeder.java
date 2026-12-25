package lab.architecture.caching;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Nạp dữ liệu một lần. Review của một sản phẩm nằm rải trên nhiều page để câu aggregate có chi phí thật. */
@Component
@DependsOnDatabaseInitialization
class DataSeeder implements InitializingBean {
    private final JdbcTemplate jdbc;
    private final int products;
    private final int reviewsPerProduct;

    DataSeeder(JdbcTemplate jdbc, @Value("${lab.products}") int products,
               @Value("${lab.reviews-per-product}") int reviewsPerProduct) {
        this.jdbc = jdbc;
        this.products = products;
        this.reviewsPerProduct = reviewsPerProduct;
    }

    @Override
    public void afterPropertiesSet() {
        Long existing = jdbc.queryForObject("SELECT count(*) FROM product", Long.class);
        if (existing != null && existing > 0) {
            return;
        }
        jdbc.update("INSERT INTO product(id, name, price) SELECT i, 'Product ' || i, 100000 + i FROM generate_series(1, ?) i",
                products);
        jdbc.update("""
                INSERT INTO review(product_id, stars)
                SELECT p, 1 + (r * 7 + p) % 5
                FROM generate_series(1, ?) r CROSS JOIN generate_series(1, ?) p
                ORDER BY r, p""", reviewsPerProduct, products);
        jdbc.execute("ANALYZE product");
        jdbc.execute("ANALYZE review");
    }
}
