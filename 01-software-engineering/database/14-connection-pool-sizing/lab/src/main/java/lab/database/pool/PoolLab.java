package lab.database.pool;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Các thí nghiệm về connection pool với HikariCP + PostgreSQL. */
public final class PoolLab {

    private PoolLab() {
    }

    public static HikariDataSource pool(EmbeddedPostgres pg, int size, long connectionTimeoutMs, long leakMs) {
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(pg.getJdbcUrl("postgres", "postgres"));
        cfg.setMaximumPoolSize(size);
        cfg.setMinimumIdle(size);                 // pool cố định — khuyến nghị của HikariCP
        cfg.setConnectionTimeout(connectionTimeoutMs);
        cfg.setPoolName("lab-" + size);
        if (leakMs > 0) {
            cfg.setLeakDetectionThreshold(leakMs);
        }
        return new HikariDataSource(cfg);
    }

    // ---------------------------------------- 1. chi phí một connection

    public record ConnectCost(double newPhysicalMsAvg, double pooledMicrosAvg, int distinctBackendPids) {
    }

    /** Mỗi connection PG = 1 process backend. Mở mới tốn ms; mượn từ pool tốn µs. */
    public static ConnectCost connectionCost(EmbeddedPostgres pg, int n) throws SQLException {
        DataSource raw = pg.getPostgresDatabase();
        java.util.Set<Integer> pids = new java.util.HashSet<>();
        long t0 = System.nanoTime();
        for (int i = 0; i < n; i++) {
            try (Connection c = raw.getConnection(); Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT pg_backend_pid()")) {
                rs.next();
                pids.add(rs.getInt(1));
            }
        }
        double rawMs = (System.nanoTime() - t0) / 1e6 / n;
        try (HikariDataSource ds = pool(pg, 2, 5000, 0)) {
            for (int i = 0; i < 50; i++) { // warm up
                ds.getConnection().close();
            }
            long t1 = System.nanoTime();
            for (int i = 0; i < n * 100; i++) {
                ds.getConnection().close();
            }
            double pooledUs = (System.nanoTime() - t1) / 1e3 / (n * 100);
            return new ConnectCost(rawMs, pooledUs, pids.size());
        }
    }

    // ------------------------------------------------ 2. pool sizing

    public record SizingResult(String workload, int poolSize, int clientThreads, int requests, long elapsedMs,
                               long p50, long p99, long maxPoolWaitMs, int timeouts) {
        public double rps() {
            return requests * 1000.0 / Math.max(1, elapsedMs);
        }

        @Override
        public String toString() {
            return String.format("%-4s pool=%-3d clients=%d req=%d  %6.0f req/s  p50=%4dms p99=%5dms maxPoolWait=%5dms timeouts=%d",
                    workload, poolSize, clientThreads, requests, rps(), p50, p99, maxPoolWaitMs, timeouts);
        }
    }

    /**
     * {clientThreads} luồng (giống thread pool của Tomcat/JBoss) bắn tổng {requests} request.
     * Mỗi request: mượn connection (có thể phải chờ) → chạy 1 câu SQL → trả connection.
     * Latency tính từ lúc request bắt đầu — gồm cả thời gian chờ pool.
     *
     * @param sql câu CPU-bound (generate_series) hoặc wait-bound (pg_sleep)
     */
    public static SizingResult sizing(EmbeddedPostgres pg, String workload, String sql, int poolSize,
                                      int clientThreads, int requests) throws Exception {
        try (HikariDataSource ds = pool(pg, poolSize, 30_000, 0)) {
            // làm nóng: mở đủ connection + cache plan
            List<Connection> warm = new ArrayList<>();
            for (int i = 0; i < poolSize; i++) {
                warm.add(ds.getConnection());
            }
            for (Connection c : warm) {
                c.close();
            }
            long[] lat = new long[requests];
            long[] poolWait = new long[requests];
            AtomicInteger next = new AtomicInteger();
            AtomicInteger timeouts = new AtomicInteger();
            ExecutorService clients = Executors.newFixedThreadPool(clientThreads);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<?>> fs = new ArrayList<>();
            for (int t = 0; t < clientThreads; t++) {
                fs.add(clients.submit(() -> {
                    go.await();
                    int i;
                    while ((i = next.getAndIncrement()) < requests) {
                        long s = System.nanoTime();
                        try (Connection c = ds.getConnection()) {
                            poolWait[i] = (System.nanoTime() - s) / 1_000_000;
                            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
                                rs.next();
                            }
                        } catch (SQLTransientConnectionException e) {
                            timeouts.incrementAndGet();
                        }
                        lat[i] = (System.nanoTime() - s) / 1_000_000;
                    }
                    return null;
                }));
            }
            long t0 = System.nanoTime();
            go.countDown();
            for (Future<?> f : fs) {
                f.get(10, TimeUnit.MINUTES);
            }
            long ms = (System.nanoTime() - t0) / 1_000_000;
            clients.shutdown();
            long[] sorted = lat.clone();
            Arrays.sort(sorted);
            long maxWait = Arrays.stream(poolWait).max().orElse(0);
            return new SizingResult(workload, poolSize, clientThreads, requests, ms,
                    sorted[(int) (requests * 0.50)], sorted[(int) (requests * 0.99)], maxWait, timeouts.get());
        }
    }

    // ------------------------------------------------ 3. pool exhaustion

    public record Exhaustion(int requests, int ok, int timedOut, int peakThreadsAwaiting, int peakActive,
                             long dbActiveSessions, String dbWaitEvent, String firstError) {
    }

    /**
     * Pool 5, connectionTimeout 500ms, 40 request đồng thời mỗi request giữ connection 1s (query chậm).
     * Nhìn từ app: rất nhiều timeout. Nhìn từ DB: chỉ 5 phiên, đang "ngủ" — DB trông rất rảnh.
     */
    public static Exhaustion exhaustion(EmbeddedPostgres pg) throws Exception {
        int requests = 40;
        try (HikariDataSource ds = pool(pg, 5, 500, 0);
             Connection observer = pg.getPostgresDatabase().getConnection()) {
            HikariPoolMXBean mx = ds.getHikariPoolMXBean();
            AtomicInteger ok = new AtomicInteger();
            AtomicInteger timedOut = new AtomicInteger();
            String[] firstError = {null};
            ExecutorService ex = Executors.newFixedThreadPool(requests);
            List<Future<?>> fs = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                fs.add(ex.submit(() -> {
                    try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
                        st.execute("SELECT pg_sleep(1)");
                        ok.incrementAndGet();
                    } catch (SQLTransientConnectionException e) {
                        timedOut.incrementAndGet();
                        synchronized (firstError) {
                            if (firstError[0] == null) {
                                firstError[0] = e.getMessage();
                            }
                        }
                    }
                    return null;
                }));
            }
            int peakAwait = 0;
            int peakActive = 0;
            long dbActive = 0;
            String dbWait = null;
            for (int k = 0; k < 8; k++) {
                Thread.sleep(50);
                peakAwait = Math.max(peakAwait, mx.getThreadsAwaitingConnection());
                peakActive = Math.max(peakActive, mx.getActiveConnections());
                try (Statement st = observer.createStatement(); ResultSet rs = st.executeQuery(
                        "SELECT count(*), max(wait_event) FROM pg_stat_activity WHERE query = 'SELECT pg_sleep(1)' AND state = 'active'")) {
                    rs.next();
                    dbActive = Math.max(dbActive, rs.getLong(1));
                    dbWait = rs.getString(2);
                }
            }
            for (Future<?> f : fs) {
                f.get(30, TimeUnit.SECONDS);
            }
            ex.shutdown();
            return new Exhaustion(requests, ok.get(), timedOut.get(), peakAwait, peakActive, dbActive, dbWait, firstError[0]);
        }
    }

    // ------------------------------------------------ 4. leak

    public record LeakOutcome(int leaked, boolean nextBorrowTimedOut, long elapsedMs, int activeAfter) {
    }

    /** Mượn connection mà không close → pool cạn dần; leakDetectionThreshold in stack trace nơi mượn. */
    public static LeakOutcome leak(EmbeddedPostgres pg) throws Exception {
        try (HikariDataSource ds = pool(pg, 3, 700, 2000)) {
            List<Connection> leaked = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                leaked.add(leakyDao(ds)); // bug: không close
            }
            Thread.sleep(2300); // vượt leakDetectionThreshold (tối thiểu Hikari cho phép: 2000ms) → Hikari log WARN "Connection leak detection triggered"
            long t = System.nanoTime();
            boolean timedOut = false;
            try (Connection c = ds.getConnection()) {
                c.isValid(1);
            } catch (SQLTransientConnectionException e) {
                timedOut = true;
            }
            long ms = (System.nanoTime() - t) / 1_000_000;
            int active = ds.getHikariPoolMXBean().getActiveConnections();
            for (Connection c : leaked) {
                c.close();
            }
            return new LeakOutcome(leaked.size(), timedOut, ms, active);
        }
    }

    /** DAO kiểu cũ: quên try-with-resources ở nhánh sớm return. */
    static Connection leakyDao(DataSource ds) throws SQLException {
        Connection c = ds.getConnection();
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT 1")) {
            rs.next();
            if (rs.getInt(1) == 1) {
                return c; // ← connection không bao giờ được trả về pool
            }
        }
        c.close();
        return null;
    }
}
