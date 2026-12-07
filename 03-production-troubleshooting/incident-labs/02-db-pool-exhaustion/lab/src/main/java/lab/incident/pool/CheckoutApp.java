package lab.incident.pool;

import com.sun.net.httpserver.HttpServer;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * checkout-service · POST /api/checkout (ghi đơn + gọi cổng thanh toán) và GET /api/orders/{id} (đọc nhanh).
 * Chạy: mvn -q compile exec:java -Dexec.args="--mode=buggy --gatewayMs=600"
 */
public final class CheckoutApp implements AutoCloseable {

    // ------------------------------------------------------------------ cổng thanh toán giả lập

    /** Payment gateway của đối tác: độ trễ điều chỉnh được (bình thường ~40ms, lúc sự cố ~600ms). */
    public static final class FakePaymentGateway implements AutoCloseable {
        final HttpServer server;
        volatile long latencyMs;

        public FakePaymentGateway(long latencyMs) throws IOException {
            this.latencyMs = latencyMs;
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 512);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.createContext("/v1/charges", ex -> {
                try {
                    Thread.sleep(this.latencyMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                byte[] body = "{\"status\":\"succeeded\"}".getBytes();
                ex.sendResponseHeaders(200, body.length);
                try (OutputStream os = ex.getResponseBody()) {
                    os.write(body);
                }
            });
            server.start();
        }

        public URI uri() {
            return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/charges");
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }

    // ------------------------------------------------------------------ service

    final HikariDataSource ds;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
            .executor(Executors.newCachedThreadPool()).build();
    final URI gateway;

    public CheckoutApp(EmbeddedPostgres pg, URI gateway, int poolSize, long connectionTimeoutMs) throws SQLException {
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(pg.getJdbcUrl("postgres", "postgres"));
        cfg.setMaximumPoolSize(poolSize);
        cfg.setMinimumIdle(poolSize);
        cfg.setConnectionTimeout(connectionTimeoutMs);
        cfg.setPoolName("checkout-pool");
        cfg.addDataSourceProperty("ApplicationName", "checkout-service");
        ds = new HikariDataSource(cfg);
        this.gateway = gateway;
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE IF EXISTS orders; CREATE TABLE orders(id bigserial PRIMARY KEY, "
                    + "customer_id int, amount int, status text, payment_ref text, created_at timestamptz DEFAULT now())");
            st.execute("INSERT INTO orders(customer_id, amount, status) SELECT g % 500, 100, 'PAID' "
                    + "FROM generate_series(1, 5000) g");
        }
        long t0 = System.nanoTime(); // chờ pool mở đủ connection
        while (ds.getHikariPoolMXBean().getIdleConnections() < poolSize && System.nanoTime() - t0 < 10_000_000_000L) {
            Thread.onSpinWait();
        }
    }

    String charge(long orderId, int amount) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(gateway).timeout(Duration.ofSeconds(10))
                .header("Idempotency-Key", "order-" + orderId)
                .POST(HttpRequest.BodyPublishers.ofString("{\"amount\":" + amount + "}")).build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
        return "ch_" + orderId + "_" + r.statusCode();
    }

    /** v5.2.0 — như @Transactional bao cả phương thức: connection bị giữ trong lúc gọi HTTP. */
    public long placeOrder(int customerId, int amount) throws Exception {
        try (Connection c = ds.getConnection()) {
            c.setAutoCommit(false);
            try {
                long id = insertPending(c, customerId, amount);
                String ref = charge(id, amount);              // HTTP bên trong transaction
                markPaid(c, id, ref);
                c.commit();
                return id;
            } catch (Exception e) {
                c.rollback();
                throw e;
            }
        }
    }

    /** Bản sửa: transaction ngắn trước và sau; không giữ connection khi gọi HTTP. */
    public long placeOrderShortTx(int customerId, int amount) throws Exception {
        long id;
        try (Connection c = ds.getConnection()) {
            id = insertPending(c, customerId, amount);       // autocommit: 1 câu
        }
        String ref = charge(id, amount);                      // KHÔNG giữ connection
        try (Connection c = ds.getConnection()) {
            markPaid(c, id, ref);
        }
        return id;
    }

    static long insertPending(Connection c, int customerId, int amount) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO orders(customer_id, amount, status) VALUES (?, ?, 'PENDING_PAYMENT') RETURNING id")) {
            ps.setInt(1, customerId);
            ps.setInt(2, amount);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    static void markPaid(Connection c, long id, String ref) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE orders SET status = 'PAID', payment_ref = ? WHERE id = ? AND status = 'PENDING_PAYMENT'")) {
            ps.setString(1, ref);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    /** GET /api/orders/{id}: một câu SELECT theo khóa chính (~0,1ms). */
    public void getOrder(long id) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT id, status, amount FROM orders WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
            }
        }
    }

    // ------------------------------------------------------------------ tải & đo

    public record LoadResult(String mode, long gatewayMs, int checkoutOk, int checkoutPoolTimeouts, long checkoutP99,
                             int readOk, int readPoolTimeouts, long readP99, int peakActive, int peakPending,
                             int peakIdleInTx, int dbCpuActive) {
        @Override
        public String toString() {
            return String.format("mode=%-5s gateway=%4dms | checkout ok=%4d poolTimeout=%4d p99=%5dms | "
                            + "GET /orders ok=%5d poolTimeout=%4d p99=%5dms | peak active=%d pending=%d | "
                            + "db: idleInTx(peak)=%d activeQueries(peak)=%d", mode, gatewayMs, checkoutOk,
                    checkoutPoolTimeouts, checkoutP99, readOk, readPoolTimeouts, readP99, peakActive, peakPending,
                    peakIdleInTx, dbCpuActive);
        }
    }

    static long p99(List<Long> l) {
        if (l.isEmpty()) {
            return -1;
        }
        List<Long> s = new ArrayList<>(l);
        Collections.sort(s);
        return s.get((int) (s.size() * 0.99));
    }

    /**
     * Tải MỞ (như traffic thật): {@code checkoutRps} checkout/s và {@code readRps} GET/s được đưa vào một pool
     * 200 worker thread (như Tomcat {@code maxThreads=200}) trong {@code seconds} giây. Latency tính từ lúc request
     * đến (gồm cả thời gian xếp hàng chờ worker). Lấy mẫu pool và pg_stat_activity mỗi 100ms.
     */
    public LoadResult load(EmbeddedPostgres pg, String mode, long gatewayMs, int checkoutRps, int readRps,
                           int seconds, PrintStream threadDumpOut) throws Exception {
        AtomicBoolean stop = new AtomicBoolean();
        List<Long> coLat = Collections.synchronizedList(new ArrayList<>());
        List<Long> rdLat = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger coTo = new AtomicInteger();
        AtomicInteger rdTo = new AtomicInteger();
        ExecutorService ex = Executors.newFixedThreadPool(200, r -> {
            Thread t = new Thread(r);
            t.setName("http-nio-8080-exec-" + THREADS.incrementAndGet());
            return t;
        });
        AtomicLong readId = new AtomicLong();
        Thread arrivals = Thread.ofPlatform().name("arrivals").start(() -> {
            long start = System.nanoTime();
            long co = 0;
            long rd = 0;
            while (!stop.get()) {
                double elapsed = (System.nanoTime() - start) / 1e9;
                while (co < elapsed * checkoutRps) {
                    long arrived = System.nanoTime();
                    ex.submit(() -> {
                        long t0 = arrived;
                        try {
                            if ("fixed".equals(mode)) {
                                placeOrderShortTx(7, 100);
                            } else {
                                placeOrder(7, 100);
                            }
                            coLat.add((System.nanoTime() - t0) / 1_000_000);
                        } catch (SQLTransientConnectionException e) {
                            coTo.incrementAndGet();
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    });
                    co++;
                }
                while (rd < elapsed * readRps) {
                    long arrived = System.nanoTime();
                    ex.submit(() -> {
                        try {
                            getOrder(1 + (readId.incrementAndGet() % 5000));
                            rdLat.add((System.nanoTime() - arrived) / 1_000_000);
                        } catch (SQLTransientConnectionException e) {
                            if (FIRST_POOL_ERROR == null) {
                                FIRST_POOL_ERROR = Thread.currentThread().getName() + " GET /api/orders -> " + e;
                            }
                            rdTo.incrementAndGet();
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    });
                    rd++;
                }
                LockSupportPark.parkMicros(500);
            }
        });
        int peakActive = 0;
        int peakPending = 0;
        int peakIdleInTx = 0;
        int peakActiveQ = 0;
        boolean dumped = false;
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        try (Connection obs = pg.getPostgresDatabase().getConnection(); Statement st = obs.createStatement()) {
            while (System.nanoTime() < end) {
                var mx = ds.getHikariPoolMXBean();
                peakActive = Math.max(peakActive, mx.getActiveConnections());
                peakPending = Math.max(peakPending, mx.getThreadsAwaitingConnection());
                try (ResultSet rs = st.executeQuery("SELECT count(*) FILTER (WHERE state = 'idle in transaction'), "
                        + "count(*) FILTER (WHERE state = 'active') FROM pg_stat_activity "
                        + "WHERE application_name = 'checkout-service'")) {
                    rs.next();
                    peakIdleInTx = Math.max(peakIdleInTx, rs.getInt(1));
                    peakActiveQ = Math.max(peakActiveQ, rs.getInt(2));
                }
                if (threadDumpOut != null && !dumped && System.nanoTime() > end - TimeUnit.SECONDS.toNanos(seconds) / 2) {
                    threadDump(threadDumpOut);
                    dumped = true;
                }
                Thread.sleep(100);
            }
        }
        stop.set(true);
        arrivals.join();
        ex.shutdown();
        ex.awaitTermination(120, TimeUnit.SECONDS);
        return new LoadResult(mode, gatewayMs, coLat.size(), coTo.get(), p99(coLat), rdLat.size(), rdTo.get(),
                p99(rdLat), peakActive, peakPending, peakIdleInTx, peakActiveQ);
    }

    static final AtomicLong THREADS = new AtomicLong();
    static volatile String FIRST_POOL_ERROR;

    static final class LockSupportPark {
        static void parkMicros(long us) {
            java.util.concurrent.locks.LockSupport.parkNanos(us * 1000);
        }
    }

    /** Thread dump rút gọn kiểu jstack: gom thread request theo "khung đỉnh có ý nghĩa". */
    static void threadDump(PrintStream out) {
        ThreadInfo[] infos = ManagementFactory.getThreadMXBean().dumpAllThreads(false, false, 40);
        Map<String, List<ThreadInfo>> groups = new ConcurrentHashMap<>();
        for (ThreadInfo ti : infos) {
            if (!ti.getThreadName().startsWith("http-nio-8080-exec-")) {
                continue;
            }
            String key = "(khác)";
            for (StackTraceElement f : ti.getStackTrace()) {
                String s = f.getClassName() + "." + f.getMethodName();
                if (s.startsWith("lab.incident.pool.CheckoutApp.") && !s.contains("lambda")) {
                    key = s;
                    break;
                }
            }
            groups.computeIfAbsent(key + " | " + ti.getThreadState(), k -> new ArrayList<>()).add(ti);
        }
        out.println("Full thread dump (rút gọn: chỉ thread http-nio-8080-exec-*, gom theo khung ứng dụng đầu tiên)");
        out.println();
        groups.entrySet().stream().sorted((a, b) -> b.getValue().size() - a.getValue().size()).forEach(e -> {
            out.println("=== " + e.getValue().size() + " threads @ " + e.getKey());
            ThreadInfo sample = e.getValue().get(0);
            out.println("\"" + sample.getThreadName() + "\" " + sample.getThreadState());
            for (StackTraceElement f : sample.getStackTrace()) {
                out.println("    at " + f);
            }
            out.println();
        });
    }

    @Override
    public void close() {
        ds.close();
    }

    public static void main(String[] args) throws Exception {
        String mode = "buggy";
        long gatewayMs = 600;
        String dumpFile = null;
        for (String a : args) {
            if (a.startsWith("--mode=")) {
                mode = a.substring(7);
            } else if (a.startsWith("--gatewayMs=")) {
                gatewayMs = Long.parseLong(a.substring(12));
            } else if (a.startsWith("--threadDump=")) {
                dumpFile = a.substring(13);
            }
        }
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start();
             FakePaymentGateway gw = new FakePaymentGateway(gatewayMs);
             CheckoutApp app = new CheckoutApp(pg, gw.uri(), 10, 1000)) {
            PrintStream dump = dumpFile == null ? null : new PrintStream(dumpFile, "UTF-8");
            System.out.println("pool=10 connectionTimeout=1000ms, Tomcat-like 200 workers, 60 checkout/s + 200 GET/s, 8s");
            System.out.println(app.load(pg, mode, gatewayMs, 60, 200, 8, dump));
            if (FIRST_POOL_ERROR != null) {
                System.out.println("first pool error: " + FIRST_POOL_ERROR);
            }
            if (dump != null) {
                dump.close();
                System.out.println("thread dump -> " + dumpFile);
            }
        }
    }
}
