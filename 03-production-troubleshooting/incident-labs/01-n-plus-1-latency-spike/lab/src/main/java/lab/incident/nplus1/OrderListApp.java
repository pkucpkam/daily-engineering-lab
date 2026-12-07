package lab.incident.nplus1;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.hibernate.stat.Statistics;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * order-query-service · GET /api/orders?page=0&size=50
 * Chạy: mvn -q compile exec:java -Dexec.args="--mode=buggy --rttMs=1"
 */
public final class OrderListApp {

    public record OrderRow(long id, String customerName, String tier, BigDecimal total, String status) {
    }

    public record PageStats(String mode, int rows, long sqlStatements, double p50Ms, double p99Ms) {
        @Override
        public String toString() {
            return String.format("mode=%-6s rows=%d sqlStatementsPerRequest=%d p50=%.1fms p99=%.1fms",
                    mode, rows, sqlStatements, p50Ms, p99Ms);
        }
    }

    /** Mô phỏng round-trip mạng app ↔ DB (prod: app và DB khác AZ, RTT ~1ms) cho MỖI câu SQL. */
    public static final class NetworkLatency implements StatementInspector {
        static volatile long rttMicros = 0;
        static final AtomicLong STATEMENTS = new AtomicLong();

        @Override
        public String inspect(String sql) {
            STATEMENTS.incrementAndGet();
            if (rttMicros > 0) {
                long until = System.nanoTime() + rttMicros * 1000;
                while (System.nanoTime() < until) {
                    Thread.onSpinWait(); // sleep trên Windows làm tròn ~15ms → spin cho chính xác
                }
            }
            if (Boolean.getBoolean("lab.showSql")) {
                System.out.println("SQL> " + sql);
            }
            return sql;
        }
    }

    private final SessionFactory sf;

    public OrderListApp(EmbeddedPostgres pg) {
        Configuration cfg = new Configuration()
                .addAnnotatedClass(Customer.class)
                .addAnnotatedClass(PurchaseOrder.class)
                .setProperty("hibernate.connection.url", pg.getJdbcUrl("postgres", "postgres"))
                .setProperty("hibernate.connection.username", "postgres")
                .setProperty("hibernate.hbm2ddl.auto", "create")
                .setProperty("hibernate.generate_statistics", "true")
                .setProperty("hibernate.session_factory.statement_inspector", NetworkLatency.class.getName());
        sf = cfg.buildSessionFactory();
    }

    public void seed(int customers, int orders) {
        sf.inTransaction(s -> {
            List<Customer> cs = new ArrayList<>();
            for (long i = 1; i <= customers; i++) {
                Customer c = new Customer(i, "Customer " + i, i % 10 == 0 ? "GOLD" : "STANDARD");
                s.persist(c);
                cs.add(c);
            }
            for (long i = 1; i <= orders; i++) {
                s.persist(new PurchaseOrder(i, LocalDate.of(2026, 11, 1).plusDays(i % 30),
                        BigDecimal.valueOf(100 + i % 900), i % 7 == 0 ? "PENDING" : "PAID",
                        cs.get((int) ((i * 7919) % customers))));
                if (i % 500 == 0) {
                    s.flush();
                    s.clear();
                }
            }
        });
    }

    /** v3.8.0 — code hiện tại của endpoint. */
    public List<OrderRow> listOrdersBuggy(int page, int size) {
        return sf.fromSession(s -> s.createSelectionQuery(
                        "from PurchaseOrder o order by o.id desc", PurchaseOrder.class)
                .setFirstResult(page * size).setMaxResults(size)
                .getResultList().stream()
                .map(o -> new OrderRow(o.getId(), o.getCustomer().getName(), o.getCustomer().getTier(),
                        o.getTotal(), o.getStatus()))
                .toList());
    }

    /** Bản sửa: lấy đúng thứ màn hình cần trong 1 câu SQL (JOIN + DTO projection). */
    public List<OrderRow> listOrdersFixed(int page, int size) {
        return sf.fromSession(s -> s.createSelectionQuery(
                        "select new lab.incident.nplus1.OrderListApp$OrderRow(o.id, c.name, c.tier, o.total, o.status) "
                                + "from PurchaseOrder o join o.customer c order by o.id desc", OrderRow.class)
                .setFirstResult(page * size).setMaxResults(size)
                .getResultList());
    }

    public PageStats measure(String mode, int requests, int size) {
        Statistics st = sf.getStatistics();
        double[] lat = new double[requests];
        long statements = 0;
        int rows = 0;
        for (int r = 0; r < requests; r++) {
            st.clear();
            long t0 = System.nanoTime();
            List<OrderRow> res = "fixed".equals(mode) ? listOrdersFixed(r % 20, size) : listOrdersBuggy(r % 20, size);
            lat[r] = (System.nanoTime() - t0) / 1e6;
            statements = st.getPrepareStatementCount();
            rows = res.size();
        }
        Arrays.sort(lat);
        return new PageStats(mode, rows, statements, lat[requests / 2], lat[(int) (requests * 0.99)]);
    }

    public void close() {
        sf.close();
    }

    public static void main(String[] args) throws Exception {
        String mode = "buggy";
        long rttMs = 1;
        for (String a : args) {
            if (a.startsWith("--mode=")) {
                mode = a.substring(7);
            } else if (a.startsWith("--rttMs=")) {
                rttMs = Long.parseLong(a.substring(8));
            }
        }
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            OrderListApp app = new OrderListApp(pg);
            app.seed(2_000, 20_000);
            NetworkLatency.rttMicros = rttMs * 1000;
            app.measure(mode, 30, 50); // warm-up
            System.out.println("[GET /api/orders?size=50] rtt=" + rttMs + "ms " + app.measure(mode, 200, 50));
            if (Boolean.getBoolean("lab.showSql")) {
                System.setProperty("lab.showSql", "true");
            }
            app.close();
        }
    }
}
