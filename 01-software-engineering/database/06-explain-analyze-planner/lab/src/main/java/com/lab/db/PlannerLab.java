package com.lab.db;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Demonstrates EXPLAIN (ANALYZE, BUFFERS) plan nodes, join algorithm transitions
 * (Nested Loop, Hash Join, Merge Join), and 5 slow-query root-cause fixes.
 */
public final class PlannerLab {

    private static final Pattern SHARED_HIT_PATTERN = Pattern.compile("shared hit=(\\d+)");
    private static final Pattern SHARED_READ_PATTERN = Pattern.compile("read=(\\d+)");
    private static final Pattern EXEC_TIME_PATTERN = Pattern.compile("Execution Time: ([0-9.]+) ms");

    private PlannerLab() {
    }

    public record PlanReport(String label, List<String> lines, long totalBuffers, double executionMs) {
        public String fullPlan() {
            return String.join("\n", lines);
        }
    }

    public static void setupDataset(Connection conn, int customerCount, int orderCount) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("DROP TABLE IF EXISTS planner_orders");
            st.execute("DROP TABLE IF EXISTS planner_customers");
            st.execute("""
                    CREATE TABLE planner_customers (
                        id BIGINT PRIMARY KEY,
                        email TEXT NOT NULL,
                        tier TEXT NOT NULL
                    )
                    """);
            st.execute("""
                    CREATE TABLE planner_orders (
                        id BIGINT PRIMARY KEY,
                        customer_id BIGINT NOT NULL,
                        status TEXT NOT NULL,
                        total_cents INT NOT NULL,
                        created_at TIMESTAMPTZ NOT NULL,
                        note TEXT NOT NULL
                    )
                    """);
            st.execute("""
                    INSERT INTO planner_customers
                    SELECT g,
                           'User' || g || '@Example.com',
                           CASE WHEN g <= 100 THEN 'VIP' ELSE 'STANDARD' END
                    FROM generate_series(1, """ + customerCount + ") g");
            st.execute("""
                    INSERT INTO planner_orders
                    SELECT g,
                           ((g - 1) % """ + customerCount + ") + 1,\n"
                    + "       CASE WHEN g % 20 = 0 THEN 'PAID' ELSE 'ARCHIVED' END,\n"
                    + "       (g % 500) * 100,\n"
                    + "       TIMESTAMPTZ '2026-01-01 00:00:00Z' + (g || ' seconds')::INTERVAL,\n"
                    + "       repeat('n', 80)\n"
                    + "FROM generate_series(1, " + orderCount + ") g");
            st.execute("CREATE INDEX idx_customers_email ON planner_customers (email)");
            st.execute("ANALYZE planner_customers");
            st.execute("ANALYZE planner_orders");
        }
    }

    public static PlanReport explainAnalyze(Connection conn, String label, String sql, String... setupSql)
            throws SQLException {
        List<String> lines = new ArrayList<>();
        boolean prevAuto = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try (Statement st = conn.createStatement()) {
            for (String s : setupSql) {
                st.execute(s);
            }
            try (ResultSet rs = st.executeQuery("EXPLAIN (ANALYZE, BUFFERS) " + sql)) {
                while (rs.next()) {
                    lines.add(rs.getString(1));
                }
            }
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(prevAuto);
        }
        return parseMetrics(label, lines);
    }

    public static void applyFix(Connection conn, String... ddlStatements) throws SQLException {
        try (Statement st = conn.createStatement()) {
            for (String ddl : ddlStatements) {
                st.execute(ddl);
            }
        }
    }

    private static PlanReport parseMetrics(String label, List<String> lines) {
        long topBuffers = 0;
        double execMs = 0.0;
        // Root node buffer line summarizes cumulative shared buffers for the entire tree.
        for (String line : lines) {
            if (topBuffers == 0 && line.contains("Buffers:")) {
                Matcher hit = SHARED_HIT_PATTERN.matcher(line);
                if (hit.find()) {
                    topBuffers += Long.parseLong(hit.group(1));
                }
                Matcher read = SHARED_READ_PATTERN.matcher(line);
                if (read.find()) {
                    topBuffers += Long.parseLong(read.group(1));
                }
            }
            Matcher exec = EXEC_TIME_PATTERN.matcher(line);
            if (exec.find()) {
                execMs = Double.parseDouble(exec.group(1));
            }
        }
        return new PlanReport(label, lines, topBuffers, execMs);
    }
}
