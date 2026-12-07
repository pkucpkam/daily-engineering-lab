package lab.incident.stats;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import javax.sql.DataSource;
import java.io.PrintStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * dispatch-service · màn hình "Đơn chờ điều phối": 50 đơn PENDING cũ nhất.
 * Chạy: mvn -q compile exec:java -Dexec.args="--mode=stale"   (stale | analyze | partial-index)
 */
public final class StaleStatsApp {

    public static final String DASHBOARD_SQL =
            "SELECT id, carrier_id, created_at FROM shipment WHERE status = 'PENDING' ORDER BY created_at LIMIT 50";

    private StaleStatsApp() {
    }

    public static EmbeddedPostgres start() throws Exception {
        return EmbeddedPostgres.builder()
                .setServerConfig("shared_preload_libraries", "pg_stat_statements")
                .setServerConfig("track_io_timing", "on")
                .start();
    }

    /**
     * Dựng trạng thái lúc sự cố:
     * 1) 1.000.000 đơn, 40% PENDING (tồn đọng sau đợt sale) → ANALYZE (thống kê chụp lúc này).
     * 2) Bảng bị đặt autovacuum_enabled = false (migration 3 tuần trước, quên bật lại).
     * 3) Batch đêm xử lý tồn đọng: chỉ còn 1.250 đơn mới nhất là PENDING. Không ai ANALYZE.
     */
    public static void setup(DataSource ds) throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE EXTENSION IF NOT EXISTS pg_stat_statements");
            st.execute("DROP TABLE IF EXISTS shipment");
            st.execute("CREATE TABLE shipment(id bigserial PRIMARY KEY, carrier_id int NOT NULL, status text NOT NULL, "
                    + "created_at timestamptz NOT NULL, payload text)");
            st.execute("INSERT INTO shipment(carrier_id, status, created_at, payload) "
                    + "SELECT 1 + g % 50, CASE WHEN g % 10 < 4 THEN 'PENDING' ELSE 'DELIVERED' END, "
                    + "timestamptz '2026-01-01' + interval '1 second' * g * 15, repeat('x', 120) "
                    + "FROM generate_series(1, 1000000) g");
            st.execute("CREATE INDEX shipment_status_idx ON shipment(status)");
            st.execute("CREATE INDEX shipment_created_at_idx ON shipment(created_at)");
            st.execute("ANALYZE shipment");
            st.execute("ALTER TABLE shipment SET (autovacuum_enabled = false)");
            st.execute("UPDATE shipment SET status = 'DELIVERED' WHERE status = 'PENDING' AND id <= 998750");
            st.execute("VACUUM shipment"); // VACUUM thường KHÔNG cập nhật thống kê cột
            st.execute("SELECT pg_stat_statements_reset()");
        }
    }

    public static List<String> explain(DataSource ds) throws SQLException {
        List<String> out = new ArrayList<>();
        try (Connection c = ds.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("EXPLAIN (ANALYZE, BUFFERS) " + DASHBOARD_SQL)) {
            while (rs.next()) {
                out.add(rs.getString(1));
            }
        }
        return out;
    }

    /** Chạy câu dashboard {@code n} lần (như 20 điều phối viên bấm refresh), trả về thời gian trung bình (ms). */
    public static double runDashboard(DataSource ds, int n) throws SQLException {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(DASHBOARD_SQL)) {
            long t0 = System.nanoTime();
            for (int i = 0; i < n; i++) {
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rs.getLong(1);
                    }
                }
            }
            return (System.nanoTime() - t0) / 1e6 / n;
        }
    }

    public static void applyMode(DataSource ds, String mode) throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            switch (mode) {
                case "analyze" -> st.execute("ANALYZE shipment");
                case "partial-index" -> st.execute(
                        "CREATE INDEX shipment_pending_created_idx ON shipment(created_at) WHERE status = 'PENDING'");
                default -> {
                }
            }
        }
    }

    static void query(Connection c, PrintStream out, String title, String sql) throws SQLException {
        out.println("-- " + title);
        out.println(sql + ";");
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            int cols = rs.getMetaData().getColumnCount();
            StringBuilder h = new StringBuilder();
            for (int i = 1; i <= cols; i++) {
                h.append(i > 1 ? " | " : " ").append(rs.getMetaData().getColumnLabel(i));
            }
            out.println(h);
            out.println("-".repeat(Math.min(110, h.length() + 2)));
            while (rs.next()) {
                StringBuilder r = new StringBuilder();
                for (int i = 1; i <= cols; i++) {
                    String v = rs.getString(i);
                    if (v != null && v.length() > 70) {
                        v = v.substring(0, 70) + "…";
                    }
                    r.append(i > 1 ? " | " : " ").append(v);
                }
                out.println(r);
            }
        }
        out.println();
    }

    /** Bằng chứng DBA thu được: pg_stat_statements, pg_stats, pg_stat_user_tables, reloptions. */
    public static void evidence(DataSource ds, PrintStream out) throws SQLException {
        try (Connection c = ds.getConnection()) {
            query(c, out, "Top câu theo tổng thời gian",
                    "SELECT calls, round(total_exec_time::numeric, 0) AS total_ms, round(mean_exec_time::numeric, 2) AS mean_ms, "
                            + "shared_blks_hit + shared_blks_read AS blks, rows, left(query, 70) AS query "
                            + "FROM pg_stat_statements WHERE query LIKE '%FROM shipment%' ORDER BY total_exec_time DESC LIMIT 3");
            query(c, out, "Planner nghĩ gì về cột status",
                    "SELECT attname, most_common_vals, most_common_freqs FROM pg_stats "
                            + "WHERE tablename = 'shipment' AND attname = 'status'");
            query(c, out, "Thực tế",
                    "SELECT status, count(*) FROM shipment GROUP BY status ORDER BY status");
            query(c, out, "Lần ANALYZE gần nhất & số thay đổi từ đó",
                    "SELECT relname, n_live_tup, n_mod_since_analyze, last_analyze IS NOT NULL AS analyzed_manually_once, "
                            + "last_autoanalyze, last_autovacuum FROM pg_stat_user_tables WHERE relname = 'shipment'");
            query(c, out, "Tùy chọn của bảng", "SELECT relname, reloptions FROM pg_class WHERE relname = 'shipment'");
        }
    }

    public static void main(String[] args) throws Exception {
        String mode = "stale";
        String evidenceFile = null;
        for (String a : args) {
            if (a.startsWith("--mode=")) {
                mode = a.substring(7);
            } else if (a.startsWith("--evidence=")) {
                evidenceFile = a.substring(11);
            }
        }
        try (EmbeddedPostgres pg = start()) {
            DataSource ds = pg.getPostgresDatabase();
            setup(ds);
            applyMode(ds, mode);
            runDashboard(ds, 3); // warm cache
            double mean = runDashboard(ds, 50);
            System.out.printf("mode=%-13s dashboard mean = %8.2f ms (50 lần)%n", mode, mean);
            explain(ds).forEach(l -> System.out.println("    " + l));
            if (evidenceFile != null) {
                try (PrintStream ps = new PrintStream(evidenceFile, "UTF-8")) {
                    evidence(ds, ps);
                }
                System.out.println("evidence -> " + evidenceFile);
            }
        }
    }
}
