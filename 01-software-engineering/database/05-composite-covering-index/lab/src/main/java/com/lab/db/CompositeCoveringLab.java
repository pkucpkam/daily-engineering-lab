package com.lab.db;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Benchmarks filter + sort + pagination before and after composite + INCLUDE covering indexes,
 * demonstrates leftmost prefix failure when filtering only on trailing column (b),
 * and quantifies write amplification across 0 vs 6 indexes on bulk INSERT.
 */
public final class CompositeCoveringLab {

    private CompositeCoveringLab() {
    }

    public record PlanSummary(String label, List<String> lines, double execTimeMs, long sharedHitBlocks) {
    }

    public record WriteAmplificationResult(
            String label,
            int indexCount,
            int insertedRows,
            long elapsedMs,
            long walBytesGenerated) {
    }

    public static void seedOrdersTable(Connection conn, int rows) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("DROP TABLE IF EXISTS merchant_orders");
            st.execute("""
                    CREATE TABLE merchant_orders (
                        id BIGINT PRIMARY KEY,
                        merchant_id INT NOT NULL,
                        status TEXT NOT NULL,
                        created_at TIMESTAMPTZ NOT NULL,
                        total_cents BIGINT NOT NULL,
                        note TEXT NOT NULL
                    )
                    """);
            st.execute("""
                    INSERT INTO merchant_orders (id, merchant_id, status, created_at, total_cents, note)
                    SELECT g,
                           1 + (g % 50),
                           CASE WHEN g % 10 = 0 THEN 'FAILED' WHEN g % 3 = 0 THEN 'PAID' ELSE 'PENDING' END,
                           TIMESTAMPTZ '2026-01-01 00:00:00+00' + (g * INTERVAL '1 second'),
                           1000 + (g % 50000),
                           repeat('n', 40)
                    FROM generate_series(1, """ + rows + ") g");
            st.execute("VACUUM ANALYZE merchant_orders");
        }
    }

    public static List<PlanSummary> compareBeforeAndAfterCoveringIndex(Connection conn) throws SQLException {
        String targetQuery = """
                SELECT id, total_cents, created_at
                FROM merchant_orders
                WHERE merchant_id = 7 AND status = 'PAID'
                ORDER BY created_at DESC
                LIMIT 20
                """;
        String trailingOnlyQuery = """
                SELECT id, note
                FROM merchant_orders
                WHERE status = 'FAILED'
                """;

        List<PlanSummary> plans = new ArrayList<>();

        // 1. Before any secondary index -> Seq Scan + Top-N heapsort
        plans.add(explain(conn, "1) Baseline (no secondary index): Seq Scan + Sort", targetQuery));

        // 2. Composite index WITHOUT INCLUDE -> Index Scan (needs heap fetch for total_cents & id)
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE INDEX idx_mo_comp ON merchant_orders (merchant_id, status, created_at DESC)");
            st.execute("VACUUM ANALYZE merchant_orders");
        }
        plans.add(explain(conn, "2) Composite (merchant_id, status, created_at DESC): No Sort, but Heap Fetches", targetQuery));

        // 3. Leftmost prefix test: index starts with merchant_id; filtering only on trailing status skips index
        plans.add(explain(conn, "3) Leftmost Prefix Trap (WHERE status='FAILED' only -> ignores idx_mo_comp)", trailingOnlyQuery));

        // 4. Replace with Covering Index using INCLUDE (id, total_cents) -> Index Only Scan (Heap Fetches: 0!)
        try (Statement st = conn.createStatement()) {
            st.execute("DROP INDEX idx_mo_comp");
            st.execute("CREATE INDEX idx_mo_covering ON merchant_orders (merchant_id, status, created_at DESC) INCLUDE (id, total_cents)");
            st.execute("VACUUM ANALYZE merchant_orders");
        }
        plans.add(explain(conn, "4) Covering (merchant_id, status, created_at DESC) INCLUDE (id, total_cents): Index Only Scan", targetQuery));

        return plans;
    }

    public static List<WriteAmplificationResult> measureWriteCost(Connection conn, int rowCount) throws SQLException {
        List<WriteAmplificationResult> results = new ArrayList<>();
        results.add(runInsertBatch(conn, "0 secondary indexes (PK only -> 1 total)", 0, rowCount));
        results.add(runInsertBatch(conn, "6 indexes (PK + 5 B-tree indexes)", 5, rowCount));
        return results;
    }

    private static WriteAmplificationResult runInsertBatch(
            Connection conn, String label, int extraIndexes, int rowCount) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("DROP TABLE IF EXISTS write_cost_test");
            st.execute("""
                    CREATE TABLE write_cost_test (
                        id BIGINT PRIMARY KEY,
                        c1 INT NOT NULL,
                        c2 INT NOT NULL,
                        c3 TEXT NOT NULL,
                        c4 BIGINT NOT NULL,
                        c5 TIMESTAMPTZ NOT NULL
                    )
                    """);
            if (extraIndexes >= 1) st.execute("CREATE INDEX i_wc_1 ON write_cost_test (c1)");
            if (extraIndexes >= 2) st.execute("CREATE INDEX i_wc_2 ON write_cost_test (c2)");
            if (extraIndexes >= 3) st.execute("CREATE INDEX i_wc_3 ON write_cost_test (c3)");
            if (extraIndexes >= 4) st.execute("CREATE INDEX i_wc_4 ON write_cost_test (c4, c1)");
            if (extraIndexes >= 5) st.execute("CREATE INDEX i_wc_5 ON write_cost_test (c5, c2) INCLUDE (c4)");
        }

        String lsnStart = queryString(conn, "SELECT pg_current_wal_lsn()::text");
        long t0 = System.nanoTime();
        try (Statement st = conn.createStatement()) {
            st.execute("""
                    INSERT INTO write_cost_test (id, c1, c2, c3, c4, c5)
                    SELECT g,
                           (g * 17) % 10000,
                           (g * 31) % 10000,
                           md5(g::text),
                           g * 100,
                           TIMESTAMPTZ '2026-01-01 00:00:00+00' + (g * INTERVAL '1 second')
                    FROM generate_series(1, """ + rowCount + ") g");
        }
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
        String lsnEnd = queryString(conn, "SELECT pg_current_wal_lsn()::text");
        long walBytes = queryLong(conn, "SELECT pg_wal_lsn_diff('" + lsnEnd + "'::pg_lsn, '" + lsnStart + "'::pg_lsn)::bigint");

        return new WriteAmplificationResult(label, 1 + extraIndexes, rowCount, elapsedMs, walBytes);
    }

    private static PlanSummary explain(Connection conn, String label, String query) throws SQLException {
        List<String> lines = new ArrayList<>();
        double execMs = 0.0;
        long hitBlocks = 0L;
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("EXPLAIN (ANALYZE, BUFFERS) " + query)) {
            while (rs.next()) {
                String line = rs.getString(1);
                lines.add(line);
                if (line.startsWith("Execution Time:")) {
                    execMs = Double.parseDouble(line.replace("Execution Time:", "").replace("ms", "").trim());
                }
                if (line.contains("Buffers: shared hit=") && hitBlocks == 0L) {
                    String afterHit = line.substring(line.indexOf("Buffers: shared hit=") + "Buffers: shared hit=".length());
                    String digits = afterHit.split("\\D+")[0];
                    if (!digits.isBlank()) {
                        hitBlocks = Long.parseLong(digits);
                    }
                }
            }
        }
        return new PlanSummary(label, lines, execMs, hitBlocks);
    }

    private static String queryString(Connection conn, String sql) throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }

    private static long queryLong(Connection conn, String sql) throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
