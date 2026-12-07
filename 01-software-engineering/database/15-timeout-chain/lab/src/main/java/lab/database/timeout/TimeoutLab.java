package lab.database.timeout;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Các thí nghiệm về timeout chain: client → app → pool → DB. */
public final class TimeoutLab {

    public static final String APP = "timeout-lab";

    private TimeoutLab() {
    }

    /** Pool Hikari; statementTimeoutMs > 0 → đặt statement_timeout cho mọi connection qua tham số startup "options". */
    public static HikariDataSource pool(EmbeddedPostgres pg, int size, long connectionTimeoutMs, long statementTimeoutMs) {
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(pg.getJdbcUrl("postgres", "postgres"));
        cfg.setMaximumPoolSize(size);
        cfg.setMinimumIdle(size);
        cfg.setConnectionTimeout(connectionTimeoutMs);
        cfg.setPoolName("chain-" + size + "-" + connectionTimeoutMs + "-" + statementTimeoutMs);
        cfg.addDataSourceProperty("ApplicationName", APP);
        if (statementTimeoutMs > 0) {
            cfg.addDataSourceProperty("options", "-c statement_timeout=" + statementTimeoutMs);
        }
        return new HikariDataSource(cfg);
    }

    static Connection raw(EmbeddedPostgres pg, Properties extra) throws SQLException {
        Properties p = new Properties();
        p.setProperty("user", "postgres");
        p.setProperty("ApplicationName", APP);
        p.putAll(extra);
        return DriverManager.getConnection("jdbc:postgresql://localhost:" + pg.getPort() + "/postgres", p);
    }

    /** Số phiên của lab đang chạy một query (state = active), nhìn từ một connection quan sát riêng. */
    public static int activeAppQueries(EmbeddedPostgres pg) throws SQLException {
        try (Connection c = pg.getPostgresDatabase().getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT count(*) FROM pg_stat_activity WHERE application_name = '" + APP
                     + "' AND state = 'active' AND query LIKE '%pg_sleep%' AND pid <> pg_backend_pid()")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    // ---------------------------------------- 1. các loại timeout

    public record Outcome(String kind, String sqlState, String message, long elapsedMs, int ghostsAfterError) {
        @Override
        public String toString() {
            return String.format("%-28s sqlstate=%-6s after=%5dms ghostsOnDb=%d  %s", kind, sqlState, elapsedMs,
                    ghostsAfterError, message);
        }
    }

    static String firstLine(String s) {
        if (s == null) {
            return "";
        }
        int i = s.indexOf('\n');
        String r = i < 0 ? s : s.substring(0, i);
        return r.length() > 110 ? r.substring(0, 110) + "…" : r;
    }

    static Outcome fail(EmbeddedPostgres pg, String kind, long t0, SQLException e) throws SQLException {
        long ms = (System.nanoTime() - t0) / 1_000_000;
        return new Outcome(kind, e.getSQLState(), firstLine(e.getMessage()), ms, activeAppQueries(pg));
    }

    public static Map<String, Outcome> timeoutKinds(EmbeddedPostgres pg) throws Exception {
        Map<String, Outcome> out = new LinkedHashMap<>();
        try (Connection setup = pg.getPostgresDatabase().getConnection(); Statement st = setup.createStatement()) {
            st.execute("DROP TABLE IF EXISTS account; CREATE TABLE account(id int PRIMARY KEY, balance int);"
                    + "INSERT INTO account VALUES (1, 100)");
        }

        // a. statement_timeout (server hủy query)
        try (Connection c = raw(pg, new Properties()); Statement st = c.createStatement()) {
            st.execute("SET statement_timeout = 300");
            long t0 = System.nanoTime();
            try {
                st.execute("SELECT pg_sleep(3)");
            } catch (SQLException e) {
                out.put("statement_timeout=300ms", fail(pg, "statement_timeout=300ms", t0, e));
            }
        }

        // b. lock_timeout (server hủy khi CHỜ KHÓA quá lâu)
        try (Connection holder = raw(pg, new Properties()); Connection c = raw(pg, new Properties());
             Statement h = holder.createStatement(); Statement st = c.createStatement()) {
            holder.setAutoCommit(false);
            h.execute("UPDATE account SET balance = balance + 1 WHERE id = 1");
            st.execute("SET lock_timeout = 300");
            long t0 = System.nanoTime();
            try {
                st.execute("UPDATE account SET balance = balance - 1 WHERE id = 1");
            } catch (SQLException e) {
                out.put("lock_timeout=300ms", fail(pg, "lock_timeout=300ms", t0, e));
            }
            holder.rollback();
        }

        // c. idle_in_transaction_session_timeout (server GIẾT phiên mở transaction rồi bỏ đó)
        try (Connection c = raw(pg, new Properties()); Statement st = c.createStatement()) {
            st.execute("SET idle_in_transaction_session_timeout = 300");
            c.setAutoCommit(false);
            st.execute("UPDATE account SET balance = balance + 1 WHERE id = 1"); // giữ row lock
            long t0 = System.nanoTime();
            Thread.sleep(700); // "gọi HTTP" trong transaction
            try {
                st.execute("SELECT 1");
            } catch (SQLException e) {
                out.put("idle_in_tx_timeout=300ms", fail(pg, "idle_in_tx_timeout=300ms", t0, e));
            }
        }

        // d. JDBC setQueryTimeout (client gửi CancelRequest qua một kết nối phụ)
        try (Connection c = raw(pg, new Properties()); Statement st = c.createStatement()) {
            st.setQueryTimeout(1);
            long t0 = System.nanoTime();
            try {
                st.execute("SELECT pg_sleep(4)");
            } catch (SQLException e) {
                out.put("jdbc setQueryTimeout=1s", fail(pg, "jdbc setQueryTimeout=1s", t0, e));
            }
        }

        // e. socketTimeout (client chỉ thôi ĐỌC socket — server không hề biết) → query "ma"
        Properties sock = new Properties();
        sock.setProperty("socketTimeout", "1");
        try (Connection c = raw(pg, sock); Statement st = c.createStatement()) {
            long t0 = System.nanoTime();
            try {
                st.execute("SELECT pg_sleep(4)");
            } catch (SQLException e) {
                Thread.sleep(200);
                out.put("pgjdbc socketTimeout=1s", fail(pg, "pgjdbc socketTimeout=1s", t0, e));
            }
        } catch (SQLException ignored) {
            // close() trên connection đã hỏng
        }
        waitNoGhosts(pg, 10_000);

        // f. loginTimeout: server nhận TCP nhưng không bao giờ trả lời handshake
        try (ServerSocket black = new ServerSocket(0)) {
            Thread acceptor = Thread.ofVirtual().start(() -> {
                List<Socket> keep = new ArrayList<>();
                try {
                    while (true) {
                        keep.add(black.accept()); // nhận rồi im lặng
                    }
                } catch (IOException ignored) {
                    // đóng server
                }
            });
            Properties p = new Properties();
            p.setProperty("user", "postgres");
            p.setProperty("loginTimeout", "1");
            long t0 = System.nanoTime();
            try (Connection c = DriverManager.getConnection("jdbc:postgresql://localhost:" + black.getLocalPort()
                    + "/postgres", p)) {
                throw new IllegalStateException("không thể kết nối được tới blackhole");
            } catch (SQLException e) {
                out.put("pgjdbc loginTimeout=1s", fail(pg, "pgjdbc loginTimeout=1s", t0, e));
            }
            acceptor.interrupt();
        }
        return out;
    }

    public static long waitNoGhosts(EmbeddedPostgres pg, long maxMs) throws Exception {
        long t0 = System.nanoTime();
        while ((System.nanoTime() - t0) / 1_000_000 < maxMs) {
            if (activeAppQueries(pg) == 0) {
                return (System.nanoTime() - t0) / 1_000_000;
            }
            Thread.sleep(50);
        }
        return -1;
    }

    // ---------------------------------------- 2. chuỗi timeout sai vs đúng

    public record ChainConfig(String name, long clientTimeoutMs, int poolSize, long connectionTimeoutMs,
                              long statementTimeoutMs, long queryMs, int requests) {
    }

    public record ChainResult(String name, int clientOk, int clientGaveUp, int ghostsAfterClientDeadline,
                              int dbCompletedForNobody, double wastedDbSeconds, long drainMs, int poolTimeouts,
                              int statementCancels) {
        @Override
        public String toString() {
            return String.format("%-34s clientOk=%2d gaveUp=%2d ghosts@deadline+300ms=%2d completedForNobody=%2d "
                            + "wastedDb=%5.1fs drain=%5dms poolTimeouts=%2d stmtCancels=%2d", name, clientOk,
                    clientGaveUp, ghostsAfterClientDeadline, dbCompletedForNobody, wastedDbSeconds, drainMs,
                    poolTimeouts, statementCancels);
        }
    }

    /** Kết quả xử lý một request phía server (app thread). */
    record Work(long endNanos, boolean dbOk, double dbSeconds, String error) {
    }

    /**
     * Mô phỏng: {@code requests} request đến cùng lúc; mỗi request được 1 thread app xử lý (như Tomcat).
     * Client chờ tối đa {@code clientTimeoutMs} rồi bỏ đi — app KHÔNG biết, vẫn làm tiếp (giống HTTP client
     * ngắt kết nối mà servlet không bị dừng).
     */
    public static ChainResult chain(EmbeddedPostgres pg, ChainConfig cfg) throws Exception {
        String sql = String.format(java.util.Locale.ROOT, "SELECT pg_sleep(%.3f)", cfg.queryMs() / 1000.0);
        try (HikariDataSource ds = pool(pg, cfg.poolSize(), cfg.connectionTimeoutMs(), cfg.statementTimeoutMs())) {
            long warm = System.nanoTime(); // làm ấm: chờ Hikari mở đủ connection (mở dần, bất đồng bộ)
            while (ds.getHikariPoolMXBean().getIdleConnections() < cfg.poolSize()
                    && System.nanoTime() - warm < TimeUnit.SECONDS.toNanos(10)) {
                Thread.sleep(20);
            }
            ExecutorService app = Executors.newFixedThreadPool(cfg.requests());
            long start = System.nanoTime();
            List<Future<Work>> fs = new ArrayList<>();
            for (int i = 0; i < cfg.requests(); i++) {
                fs.add(app.submit(() -> {
                    double dbSec = 0;
                    try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
                        long q0 = System.nanoTime();
                        try {
                            st.execute(sql);
                            dbSec = (System.nanoTime() - q0) / 1e9;
                            return new Work(System.nanoTime(), true, dbSec, null);
                        } catch (SQLException e) {
                            dbSec = (System.nanoTime() - q0) / 1e9;
                            return new Work(System.nanoTime(), false, dbSec, e.getSQLState());
                        }
                    } catch (SQLException e) { // không lấy được connection
                        return new Work(System.nanoTime(), false, dbSec, "POOL");
                    }
                }));
            }
            long deadline = start + TimeUnit.MILLISECONDS.toNanos(cfg.clientTimeoutMs());
            boolean[] gaveUp = new boolean[fs.size()];
            int clientOk = 0;
            for (int i = 0; i < fs.size(); i++) {
                long left = deadline - System.nanoTime();
                try {
                    Work w = fs.get(i).get(Math.max(0, left), TimeUnit.NANOSECONDS);
                    if (w.dbOk()) {
                        clientOk++;
                    }
                    // lỗi trả về trước deadline: client nhận lỗi nhanh (fail fast) — không tính là "bỏ đi"
                } catch (TimeoutException e) {
                    gaveUp[i] = true;
                }
            }
            long sampleAt = deadline + TimeUnit.MILLISECONDS.toNanos(300);
            long sleep = (sampleAt - System.nanoTime()) / 1_000_000;
            if (sleep > 0) {
                Thread.sleep(sleep);
            }
            int ghosts = activeAppQueries(pg);
            int forNobody = 0;
            int poolTimeouts = 0;
            int cancels = 0;
            int gaveUpCount = 0;
            double wasted = 0;
            long lastEnd = start;
            for (int i = 0; i < fs.size(); i++) {
                Work w = fs.get(i).get(60, TimeUnit.SECONDS);
                lastEnd = Math.max(lastEnd, w.endNanos());
                if ("POOL".equals(w.error())) {
                    poolTimeouts++;
                }
                if ("57014".equals(w.error())) {
                    cancels++;
                }
                if (gaveUp[i]) {
                    gaveUpCount++;
                    wasted += w.dbSeconds();
                    if (w.dbOk()) {
                        forNobody++;
                    }
                }
            }
            app.shutdown();
            return new ChainResult(cfg.name(), clientOk, gaveUpCount, ghosts, forNobody, wasted,
                    (lastEnd - start) / 1_000_000, poolTimeouts, cancels);
        }
    }
}
