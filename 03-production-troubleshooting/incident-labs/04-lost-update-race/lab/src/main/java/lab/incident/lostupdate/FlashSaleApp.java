package lab.incident.lostupdate;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * inventory-service · POST /api/flash-sale/{sku}/buy — 100 người mua cùng lúc, tồn kho 50.
 * Chạy: mvn -q compile exec:java -Dexec.args="--mode=buggy"
 */
public final class FlashSaleApp {

    public enum Mode { BUGGY, ATOMIC, OPTIMISTIC, FOR_UPDATE }

    public record Result(Mode mode, int buyers, int initialStock, int ordersCreated, int finalStock,
                         int rejectedSoldOut, int optimisticRetries, long elapsedMs) {
        public int oversold() {
            return ordersCreated - initialStock;
        }

        public boolean consistent() {
            return initialStock - ordersCreated == finalStock && finalStock >= 0;
        }

        @Override
        public String toString() {
            return String.format("mode=%-10s buyers=%d stock=%d → orders=%3d finalStock=%3d soldOut=%3d "
                            + "retries=%3d | expected finalStock=%d → %s (%dms)", mode, buyers, initialStock,
                    ordersCreated, finalStock, rejectedSoldOut, optimisticRetries, initialStock - ordersCreated,
                    consistent() ? "OK" : "LỆCH " + (finalStock - (initialStock - ordersCreated)), elapsedMs);
        }
    }

    private FlashSaleApp() {
    }

    static void schema(DataSource ds, int stock) throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE IF EXISTS sale_order, product");
            st.execute("CREATE TABLE product(sku text PRIMARY KEY, stock int NOT NULL, version int NOT NULL DEFAULT 0)");
            st.execute("CREATE TABLE sale_order(id bigserial PRIMARY KEY, sku text, buyer int, "
                    + "stock_seen int, created_at timestamptz DEFAULT clock_timestamp())");
            st.execute("INSERT INTO product VALUES ('IPHONE-17-256', " + stock + ", 0)");
        }
    }

    /** "Kiểm tra khuyến mãi/giới hạn mua" — gọi service khác, ~3ms (cửa sổ race). */
    static void validatePromotion() throws InterruptedException {
        long until = System.nanoTime() + 3_000_000;
        while (System.nanoTime() < until) {
            Thread.onSpinWait();
        }
    }

    /** Trả về: 1 = mua được, 0 = hết hàng; số lần retry optimistic cộng vào retries[0]. */
    static int buy(Connection c, Mode mode, int buyer, int[] retries) throws Exception {
        String sku = "IPHONE-17-256";
        switch (mode) {
            case BUGGY -> { // v2.3: đọc → kiểm tra → tính ở app → ghi giá trị tuyệt đối (READ COMMITTED)
                c.setAutoCommit(false);
                int stock;
                try (PreparedStatement ps = c.prepareStatement("SELECT stock FROM product WHERE sku = ?")) {
                    ps.setString(1, sku);
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        stock = rs.getInt(1);
                    }
                }
                if (stock <= 0) {
                    c.rollback();
                    return 0;
                }
                validatePromotion();
                try (PreparedStatement up = c.prepareStatement("UPDATE product SET stock = ? WHERE sku = ?")) {
                    up.setInt(1, stock - 1);
                    up.setString(2, sku);
                    up.executeUpdate();
                }
                insertOrder(c, sku, buyer, stock);
                c.commit();
                return 1;
            }
            case ATOMIC -> { // điều kiện + trừ trong MỘT câu lệnh
                c.setAutoCommit(false);
                validatePromotion();
                try (PreparedStatement up = c.prepareStatement(
                        "UPDATE product SET stock = stock - 1 WHERE sku = ? AND stock >= 1 RETURNING stock")) {
                    up.setString(1, sku);
                    try (ResultSet rs = up.executeQuery()) {
                        if (!rs.next()) {
                            c.rollback();
                            return 0;
                        }
                        insertOrder(c, sku, buyer, rs.getInt(1) + 1);
                    }
                }
                c.commit();
                return 1;
            }
            case FOR_UPDATE -> { // khóa dòng khi đọc
                c.setAutoCommit(false);
                int stock;
                try (PreparedStatement ps = c.prepareStatement("SELECT stock FROM product WHERE sku = ? FOR UPDATE")) {
                    ps.setString(1, sku);
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        stock = rs.getInt(1);
                    }
                }
                if (stock <= 0) {
                    c.rollback();
                    return 0;
                }
                validatePromotion(); // ⚠ đang giữ khóa dòng trong lúc gọi service khác
                try (PreparedStatement up = c.prepareStatement("UPDATE product SET stock = ? WHERE sku = ?")) {
                    up.setInt(1, stock - 1);
                    up.setString(2, sku);
                    up.executeUpdate();
                }
                insertOrder(c, sku, buyer, stock);
                c.commit();
                return 1;
            }
            case OPTIMISTIC -> { // @Version: UPDATE ... WHERE version = ?; 0 dòng → đọc lại, thử lại
                c.setAutoCommit(false);
                while (true) {
                    int stock;
                    int version;
                    try (PreparedStatement ps = c.prepareStatement("SELECT stock, version FROM product WHERE sku = ?")) {
                        ps.setString(1, sku);
                        try (ResultSet rs = ps.executeQuery()) {
                            rs.next();
                            stock = rs.getInt(1);
                            version = rs.getInt(2);
                        }
                    }
                    if (stock <= 0) {
                        c.rollback();
                        return 0;
                    }
                    validatePromotion();
                    try (PreparedStatement up = c.prepareStatement(
                            "UPDATE product SET stock = ?, version = version + 1 WHERE sku = ? AND version = ?")) {
                        up.setInt(1, stock - 1);
                        up.setString(2, sku);
                        up.setInt(3, version);
                        if (up.executeUpdate() == 0) {
                            c.rollback();
                            retries[0]++;
                            continue;
                        }
                    }
                    insertOrder(c, sku, buyer, stock);
                    c.commit();
                    return 1;
                }
            }
            default -> throw new IllegalStateException();
        }
    }

    static void insertOrder(Connection c, String sku, int buyer, int stockSeen) throws SQLException {
        try (PreparedStatement ins = c.prepareStatement(
                "INSERT INTO sale_order(sku, buyer, stock_seen) VALUES (?, ?, ?)")) {
            ins.setString(1, sku);
            ins.setInt(2, buyer);
            ins.setInt(3, stockSeen);
            ins.executeUpdate();
        }
    }

    public static Result run(DataSource ds, Mode mode, int buyers, int stock) throws Exception {
        schema(ds, stock);
        ExecutorService ex = Executors.newFixedThreadPool(buyers);
        CountDownLatch ready = new CountDownLatch(buyers);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<int[]>> fs = new ArrayList<>();
        for (int b = 1; b <= buyers; b++) {
            int buyer = b;
            fs.add(ex.submit(() -> {
                try (Connection c = ds.getConnection()) {
                    ready.countDown();
                    go.await(); // 10:00:00 mở bán
                    int[] retries = new int[1];
                    int ok = buy(c, mode, buyer, retries);
                    return new int[]{ok, retries[0]};
                }
            }));
        }
        ready.await();
        long t0 = System.nanoTime();
        go.countDown();
        int orders = 0;
        int soldOut = 0;
        int retries = 0;
        for (Future<int[]> f : fs) {
            int[] r = f.get(60, TimeUnit.SECONDS);
            orders += r[0];
            soldOut += 1 - r[0];
            retries += r[1];
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        ex.shutdown();
        int finalStock;
        int dbOrders;
        try (Connection c = ds.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT (SELECT stock FROM product), (SELECT count(*) FROM sale_order)")) {
            rs.next();
            finalStock = rs.getInt(1);
            dbOrders = rs.getInt(2);
        }
        if (dbOrders != orders) {
            throw new IllegalStateException("đếm đơn lệch: " + dbOrders + " vs " + orders);
        }
        return new Result(mode, buyers, stock, orders, finalStock, soldOut, retries, ms);
    }

    /** Bằng chứng: các đơn "nhìn thấy" cùng một giá trị tồn kho. */
    public static List<String> duplicateStockSeen(DataSource ds) throws SQLException {
        List<String> out = new ArrayList<>();
        try (Connection c = ds.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT stock_seen, count(*), array_agg(buyer ORDER BY buyer) "
                     + "FROM sale_order GROUP BY stock_seen HAVING count(*) > 1 ORDER BY stock_seen DESC")) {
            while (rs.next()) {
                out.add(String.format("stock_seen=%2d  orders=%d  buyers=%s", rs.getInt(1), rs.getInt(2), rs.getString(3)));
            }
        }
        return out;
    }

    public static void main(String[] args) throws Exception {
        String mode = "all";
        for (String a : args) {
            if (a.startsWith("--mode=")) {
                mode = a.substring(7);
            }
        }
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();
            for (Mode m : Mode.values()) {
                if (!"all".equals(mode) && !m.name().equalsIgnoreCase(mode)) {
                    continue;
                }
                System.out.println(run(ds, m, 100, 50));
                if (m == Mode.BUGGY) {
                    List<String> d = duplicateStockSeen(ds);
                    System.out.println("    nhóm đơn cùng stock_seen: " + d.size() + " (top 5)");
                    d.stream().limit(5).forEach(x -> System.out.println("    " + x));
                }
            }
        }
    }
}
