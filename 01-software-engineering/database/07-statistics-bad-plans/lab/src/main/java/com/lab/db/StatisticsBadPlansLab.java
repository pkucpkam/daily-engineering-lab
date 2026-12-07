package com.lab.db;

import org.postgresql.PGStatement;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reproduces bad PostgreSQL query plans caused by:
 * (1) stale statistics after skewed bulk ingest before ANALYZE,
 * (2) independence assumption on correlated columns fixed by CREATE STATISTICS,
 * (3) generic vs custom prepared statement plans on heavily skewed tenants.
 */
public final class StatisticsBadPlansLab {

    private static final Pattern ROOT_EST_PATTERN = Pattern.compile("\\(cost=[0-9.]+\\.\\.[0-9.]+ rows=(\\d+)");
    private static final Pattern ROOT_ACT_PATTERN = Pattern.compile("\\(actual time=[0-9.]+\\.\\.[0-9.]+ rows=(\\d+)");

    private StatisticsBadPlansLab() {
    }

    public record PlanEstimate(String label, long estimatedRows, long actualRows, List<String> lines) {
        public String firstNode() {
            return lines.isEmpty() ? "" : lines.get(0).trim();
        }
    }

    public record PreparedPlanStats(String name, long genericPlans, long customPlans) {
    }

    public static void setupInitialSmallSeed(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("DROP TABLE IF EXISTS skewed_events");
            st.execute("""
                    CREATE TABLE skewed_events (
                        id BIGINT PRIMARY KEY,
                        country TEXT NOT NULL,
                        city TEXT NOT NULL,
                        tenant_id INT NOT NULL,
                        payload TEXT NOT NULL
                    )
                    """);
            st.execute("ALTER TABLE skewed_events SET (autovacuum_enabled = false)");
            st.execute("""
                    INSERT INTO skewed_events
                    SELECT g, 'SG', 'SIN', (g % 20) + 2, repeat('x', 80)
                    FROM generate_series(1, 100) g
                    """);
            st.execute("CREATE INDEX idx_skew_country ON skewed_events (country)");
            st.execute("CREATE INDEX idx_skew_city ON skewed_events (city)");
            st.execute("CREATE INDEX idx_skew_tenant ON skewed_events (tenant_id)");
            st.execute("ANALYZE skewed_events");
        }
    }

    public static void bulkLoadSkewedDataWithoutAnalyze(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            // 45,000 rows concentrated on tenant 1, plus strong correlation:
            // country='VN' always paired with city='HCMC' (~25k), plus other skewed pairs
            st.execute("""
                    INSERT INTO skewed_events
                    SELECT 100 + g,
                           CASE
                               WHEN g <= 25000 THEN 'VN'
                               WHEN g <= 40000 THEN 'JP'
                               ELSE 'KR'
                           END,
                           CASE
                               WHEN g <= 25000 THEN 'HCMC'
                               WHEN g <= 40000 THEN 'TYO'
                               ELSE 'SEL'
                           END,
                           CASE WHEN g <= 45000 THEN 1 ELSE ((g % 100) + 2) END,
                           repeat('x', 80)
                    FROM generate_series(1, 50000) g
                    """);
        }
    }

    public static PlanEstimate explainAnalyze(Connection conn, String label, String sql) throws SQLException {
        List<String> lines = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("EXPLAIN (ANALYZE, BUFFERS) " + sql)) {
            while (rs.next()) {
                lines.add(rs.getString(1));
            }
        }
        String first = lines.isEmpty() ? "" : lines.get(0);
        long est = extractLong(ROOT_EST_PATTERN, first);
        long act = extractLong(ROOT_ACT_PATTERN, first);
        return new PlanEstimate(label, est, act, lines);
    }

    public static String inspectPgStatsSummary(Connection conn) throws SQLException {
        String sql = """
                SELECT attname, n_distinct::text, array_to_string(most_common_vals::text::text[], ',')
                FROM pg_stats
                WHERE tablename = 'skewed_events' AND attname IN ('country', 'city', 'tenant_id')
                ORDER BY attname
                """;
        StringBuilder sb = new StringBuilder();
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                sb.append(rs.getString(1))
                        .append("[n_distinct=").append(rs.getString(2))
                        .append(", mcv=").append(rs.getString(3)).append("] ");
            }
        }
        return sb.toString().trim();
    }

    public static void runAnalyze(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("ANALYZE skewed_events");
        }
    }

    public static void createExtendedStatsAndAnalyze(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE STATISTICS IF NOT EXISTS st_country_city (dependencies, mcv) ON country, city FROM skewed_events");
            st.execute("ANALYZE skewed_events");
        }
    }

    public static List<PreparedPlanStats> exercisePreparedPlanCache(Connection conn, int[] tenantSequence, String planCacheMode)
            throws SQLException {
        List<PreparedPlanStats> result = new ArrayList<>();
        try (Statement st = conn.createStatement()) {
            st.execute("DEALLOCATE ALL");
            st.execute("SET plan_cache_mode = '" + planCacheMode + "'");
        }
        String query = "SELECT id, payload FROM skewed_events WHERE tenant_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(query)) {
            // Force server-side named statement from execution #1 so PG plan cache tracks custom vs generic plans.
            ps.unwrap(PGStatement.class).setPrepareThreshold(1);
            for (int tenantId : tenantSequence) {
                ps.setInt(1, tenantId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        // consume rows
                    }
                }
            }
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery(
                         "SELECT name, generic_plans, custom_plans FROM pg_prepared_statements")) {
                while (rs.next()) {
                    result.add(new PreparedPlanStats(rs.getString(1), rs.getLong(2), rs.getLong(3)));
                }
            }
        } finally {
            try (Statement st = conn.createStatement()) {
                st.execute("RESET plan_cache_mode");
            }
        }
        return result;
    }

    public static String explainGenericVsCustomForWhaleTenant(Connection conn, String planCacheMode) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("DEALLOCATE ALL");
            st.execute("SET plan_cache_mode = '" + planCacheMode + "'");
            st.execute("PREPARE tenant_lookup(INT) AS SELECT id, payload FROM skewed_events WHERE tenant_id = $1");
            List<String> lines = new ArrayList<>();
            // Warm up 6 executions on tiny tenant 50 so PG evaluates/picks generic plan if auto
            for (int i = 0; i < 6; i++) {
                try (ResultSet rs = st.executeQuery("EXECUTE tenant_lookup(50)")) {
                    while (rs.next()) {
                        // drain
                    }
                }
            }
            // Execution #7 hits whale tenant 1 (45,000 / 50,100 rows = 90%)!
            try (ResultSet rs = st.executeQuery("EXPLAIN (ANALYZE, BUFFERS) EXECUTE tenant_lookup(1)")) {
                while (rs.next()) {
                    lines.add(rs.getString(1));
                }
            }
            st.execute("DEALLOCATE tenant_lookup");
            st.execute("RESET plan_cache_mode");
            return String.join("\n", lines);
        }
    }

    private static long extractLong(Pattern pattern, String input) {
        Matcher m = pattern.matcher(input);
        return m.find() ? Long.parseLong(m.group(1)) : -1L;
    }
}
