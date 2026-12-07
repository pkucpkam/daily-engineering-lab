package lab.incident.deadlock;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * fulfillment-service: hai nghiệp vụ chạy đồng thời trên cùng dữ liệu.
 * - cancelOrder (API, người dùng hủy đơn): sửa đơn hàng rồi trả hàng giữ chỗ về kho.
 * - restock (job nhập kho, mỗi lần một SKU): cộng tồn kho rồi đánh dấu các đơn chờ hàng của SKU.
 * Chạy: mvn -q compile exec:java -Dexec.args="--mode=buggy"
 */
public final class FulfillmentApp {

    static final int SKUS = 4;
    static final int ORDERS_PER_SKU = 5;

    public static volatile String FIRST_DEADLOCK;

    private FulfillmentApp() {
    }

    public static void schema(DataSource ds) throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE IF EXISTS order_line, inventory");
            st.execute("CREATE TABLE inventory(sku text PRIMARY KEY, on_hand int NOT NULL, reserved int NOT NULL)");
            st.execute("CREATE TABLE order_line(id int PRIMARY KEY, sku text NOT NULL REFERENCES inventory, "
                    + "qty int NOT NULL, status text NOT NULL, updated_at timestamptz)");
            st.execute("CREATE INDEX ON order_line(sku)");
            for (int s = 1; s <= SKUS; s++) {
                st.execute("INSERT INTO inventory VALUES ('SKU-" + s + "', 1000, 0)");
            }
            int id = 1;
            for (int s = 1; s <= SKUS; s++) {
                for (int o = 0; o < ORDERS_PER_SKU; o++) {
                    st.execute("INSERT INTO order_line VALUES (" + (id++) + ", 'SKU-" + s + "', 1, 'BACKORDER', now())");
                }
            }
        }
    }

    static String skuOf(int orderId) {
        return "SKU-" + (1 + (orderId - 1) / ORDERS_PER_SKU);
    }

    /** v4.1 — API hủy đơn: order_line trước, inventory sau. */
    static void cancelOrder(Connection c, int orderId) throws SQLException {
        try (PreparedStatement o = c.prepareStatement(
                "UPDATE order_line SET status = 'CANCELLED', updated_at = now() WHERE id = ?");
             PreparedStatement i = c.prepareStatement(
                     "UPDATE inventory SET reserved = reserved - 1 WHERE sku = ?")) {
            o.setInt(1, orderId);
            o.executeUpdate();
            i.setString(1, skuOf(orderId));
            i.executeUpdate();
        }
    }

    /** v4.1 — job nhập kho: inventory trước, order_line (nhiều dòng) sau. */
    static void restock(Connection c, String sku) throws SQLException {
        try (PreparedStatement i = c.prepareStatement(
                "UPDATE inventory SET on_hand = on_hand + 10 WHERE sku = ?");
             PreparedStatement o = c.prepareStatement(
                     "UPDATE order_line SET status = 'READY_TO_SHIP', updated_at = now() WHERE sku = ? AND status <> 'SHIPPED'")) {
            i.setString(1, sku);
            i.executeUpdate();
            o.setString(1, sku);
            o.executeUpdate();
        }
    }

    /** Bản sửa: cả hai nghiệp vụ khóa theo CÙNG thứ tự — inventory (cha) trước, order_line (con) theo id. */
    static void cancelOrderFixed(Connection c, int orderId) throws SQLException {
        try (PreparedStatement i = c.prepareStatement(
                "UPDATE inventory SET reserved = reserved - 1 WHERE sku = ?");
             PreparedStatement o = c.prepareStatement(
                     "UPDATE order_line SET status = 'CANCELLED', updated_at = now() WHERE id = ?")) {
            i.setString(1, skuOf(orderId));
            i.executeUpdate();
            o.setInt(1, orderId);
            o.executeUpdate();
        }
    }

    static void restockFixed(Connection c, String sku) throws SQLException {
        try (PreparedStatement i = c.prepareStatement(
                "UPDATE inventory SET on_hand = on_hand + 10 WHERE sku = ?");
             PreparedStatement lock = c.prepareStatement(
                     "SELECT id FROM order_line WHERE sku = ? ORDER BY id FOR UPDATE");
             PreparedStatement o = c.prepareStatement(
                     "UPDATE order_line SET status = 'READY_TO_SHIP', updated_at = now() WHERE sku = ? AND status <> 'SHIPPED'")) {
            i.setString(1, sku);
            i.executeUpdate();
            lock.setString(1, sku);
            lock.executeQuery().close();
            o.setString(1, sku);
            o.executeUpdate();
        }
    }

    public record Result(String mode, int ops, int deadlocks, int retriesExhausted, double opsPerSec, long p99Ms) {
        @Override
        public String toString() {
            return String.format("mode=%-5s ops=%5d (%6.1f ops/s) deadlocks(40P01)=%4d failedAfterRetry=%d p99=%5dms",
                    mode, ops, opsPerSec, deadlocks, retriesExhausted, p99Ms);
        }
    }

    /** {@code apiThreads} thread hủy đơn ngẫu nhiên + {@code jobThreads} thread nhập kho SKU ngẫu nhiên. */
    public static Result run(DataSource ds, String mode, int apiThreads, int jobThreads, int seconds,
                             int maxRetries) throws Exception {
        schema(ds);
        boolean fixed = "fixed".equals(mode);
        AtomicBoolean stop = new AtomicBoolean();
        AtomicInteger ops = new AtomicInteger();
        AtomicInteger deadlocks = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        List<Long> lat = Collections.synchronizedList(new ArrayList<>());
        ExecutorService ex = Executors.newFixedThreadPool(apiThreads + jobThreads);
        for (int t = 0; t < apiThreads + jobThreads; t++) {
            boolean job = t >= apiThreads;
            ex.submit(() -> {
                try (Connection c = ds.getConnection()) {
                    c.setAutoCommit(false);
                    ThreadLocalRandom r = ThreadLocalRandom.current();
                    while (!stop.get()) {
                        int orderId = 1 + r.nextInt(SKUS * ORDERS_PER_SKU);
                        String sku = "SKU-" + (1 + r.nextInt(SKUS));
                        long t0 = System.nanoTime();
                        for (int attempt = 0; ; attempt++) {
                            try {
                                if (job) {
                                    if (fixed) {
                                        restockFixed(c, sku);
                                    } else {
                                        restock(c, sku);
                                    }
                                } else if (fixed) {
                                    cancelOrderFixed(c, orderId);
                                } else {
                                    cancelOrder(c, orderId);
                                }
                                c.commit();
                                ops.incrementAndGet();
                                lat.add((System.nanoTime() - t0) / 1_000_000);
                                break;
                            } catch (SQLException e) {
                                c.rollback();
                                if (!"40P01".equals(e.getSQLState())) {
                                    throw e;
                                }
                                deadlocks.incrementAndGet();
                                if (FIRST_DEADLOCK == null) {
                                    FIRST_DEADLOCK = (job ? "[restock-job] " : "[api cancelOrder] ") + e.getMessage();
                                }
                                if (attempt >= maxRetries) {
                                    failed.incrementAndGet();
                                    break;
                                }
                            }
                        }
                    }
                }
                return null;
            });
        }
        long t0 = System.nanoTime();
        Thread.sleep(TimeUnit.SECONDS.toMillis(seconds));
        stop.set(true);
        ex.shutdown();
        ex.awaitTermination(30, TimeUnit.SECONDS);
        double secs = (System.nanoTime() - t0) / 1e9;
        List<Long> s = new ArrayList<>(lat);
        Collections.sort(s);
        long p99 = s.isEmpty() ? -1 : s.get((int) (s.size() * 0.99));
        return new Result(mode, ops.get(), deadlocks.get(), failed.get(), ops.get() / secs, p99);
    }

    public static void main(String[] args) throws Exception {
        String mode = "buggy";
        int retries = 0;
        for (String a : args) {
            if (a.startsWith("--mode=")) {
                mode = a.substring(7);
            } else if (a.startsWith("--retries=")) {
                retries = Integer.parseInt(a.substring(10));
            }
        }
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder()
                .setServerConfig("log_lock_waits", "on")
                .setServerConfig("deadlock_timeout", "1s")
                .start()) {
            System.out.println("8 API threads (cancelOrder) + 2 job threads (restock), 10s, retries=" + retries);
            System.out.println(run(pg.getPostgresDatabase(), mode, 8, 2, 10, retries));
            if (FIRST_DEADLOCK != null) {
                System.out.println("first deadlock error: " + FIRST_DEADLOCK);
            }
        }
    }
}
