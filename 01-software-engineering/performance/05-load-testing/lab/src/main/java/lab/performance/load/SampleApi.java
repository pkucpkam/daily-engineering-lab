package lab.performance.load;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * API mẫu để load test: GET /api/quote.
 * Mỗi request: ~0,2ms CPU + giữ 1 "DB connection" trong 20ms. "DB pool" có 4 connection.
 * → Little: throughput trần = 4 / 20ms = 200 req/s. Đó là điểm gãy bạn phải TÌM RA bằng load test.
 * GET /metrics: số liệu phía server (USE của DB pool + RED) để ghép với số phía client.
 */
public final class SampleApi implements AutoCloseable {

    public static final int DEFAULT_PORT = 8080;

    private final HttpServer server;
    private final ExecutorService workers;
    private final Semaphore dbPool;
    private final int dbConnections;
    private final long dbHoldNanos;
    private final long poolTimeoutMillis;
    private final AtomicLong requests = new AtomicLong();
    private final AtomicLong errors = new AtomicLong();
    private final AtomicInteger inflight = new AtomicInteger();
    private volatile int maxInflight = Integer.MAX_VALUE;

    public SampleApi(int port, int dbConnections, long dbHoldMillis, long poolTimeoutMillis, int workerThreads)
            throws IOException {
        this.dbPool = new Semaphore(dbConnections, true);
        this.dbConnections = dbConnections;
        this.dbHoldNanos = dbHoldMillis * 1_000_000L;
        this.poolTimeoutMillis = poolTimeoutMillis;
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 2_000);
        this.workers = Executors.newFixedThreadPool(workerThreads);
        server.setExecutor(workers);
        server.createContext("/api/quote", this::quote);
        server.createContext("/metrics", this::metrics);
    }

    public static SampleApi startDefault(int port) throws IOException {
        SampleApi api = new SampleApi(port, 4, 20, 1_000, 64);
        api.start();
        return api;
    }

    /**
     * Admission control (bài E8): quá {@code limit} request đang xử lý thì trả 503 ngay,
     * thay vì để chúng xếp hàng vô hạn trong executor.
     */
    public SampleApi withMaxInflight(int limit) {
        this.maxInflight = limit;
        return this;
    }

    public void start() {
        server.start();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    private void quote(HttpExchange ex) throws IOException {
        inflight.incrementAndGet();
        requests.incrementAndGet();
        try {
            if (inflight.get() > maxInflight) {
                errors.incrementAndGet();
                send(ex, 503, "{\"error\":\"overloaded\"}");
                return;
            }
            burnCpuMicros(200);
            boolean got;
            try {
                got = dbPool.tryAcquire(poolTimeoutMillis, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                got = false;
            }
            if (!got) {                                   // pool cạn quá lâu → fail fast, giống Hikari connectionTimeout
                errors.incrementAndGet();
                send(ex, 503, "{\"error\":\"db pool timeout\"}");
                return;
            }
            try {
                PreciseSleep.sleepNanos(dbHoldNanos);   // query 20ms (park + spin: chính xác cả trên Windows)
            } finally {
                dbPool.release();
            }
            send(ex, 200, "{\"price\":125000}");
        } finally {
            inflight.decrementAndGet();
        }
    }

    private void metrics(HttpExchange ex) throws IOException {
        send(ex, 200, metricsText());
    }

    public String metricsText() {
        return "requests_total " + requests.get() + "\n"
                + "errors_total " + errors.get() + "\n"
                + "inflight " + inflight.get() + "\n"
                + "db_pool_active " + (dbConnections - dbPool.availablePermits()) + "\n"
                + "db_pool_waiting " + dbPool.getQueueLength() + "\n";
    }

    public int dbPoolWaiting() {
        return dbPool.getQueueLength();
    }

    public long errors() {
        return errors.get();
    }

    static void burnCpuMicros(long micros) {
        long end = System.nanoTime() + micros * 1_000;
        long x = 0;
        while (System.nanoTime() < end) x++;
        if (x == 42) System.out.print("");
    }

    private static void send(HttpExchange ex, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(status, b.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(b);
        }
    }

    @Override
    public void close() {
        server.stop(0);
        workers.shutdownNow();
    }

    /** Chạy riêng API để bắn tải bằng k6: mvn -q compile exec:java -Dexec.mainClass=lab.performance.load.SampleApi */
    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_PORT;
        startDefault(port);
        System.out.println("SampleApi đang chạy: http://127.0.0.1:" + port + "/api/quote  (metrics: /metrics). Ctrl+C để dừng.");
        Thread.currentThread().join();
    }
}
