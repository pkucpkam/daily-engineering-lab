package com.lab.db;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Benchmarks B-tree vs BRIN size & scan time on monotonic append-only log rows,
 * demonstrates GIN pg_trgm accelerating LIKE '%substring%' & GIN tsvector full-text search,
 * plus Partial Index and Expression Index (lower(email)).
 */
public final class IndexTypesLab {

    private IndexTypesLab() {
    }

    public record BrinVsBtreeComparison(
            int rowCount,
            long tableBytes,
            long btreeBytes,
            long brinBytes,
            double btreeRangeMs,
            double brinRangeMs,
            String brinPlanHeadline) {
    }

    public record SpecializedIndexCheck(
            String label,
            long indexBytes,
            String planText,
            double execTimeMs) {
    }

    public static BrinVsBtreeComparison compareBtreeVsBrinOnTimeSeries(Connection conn, int rowCount) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("DROP TABLE IF EXISTS app_logs");
            st.execute("""
                    CREATE TABLE app_logs (
                        id BIGINT NOT NULL,
                        created_at TIMESTAMPTZ NOT NULL,
                        level TEXT NOT NULL,
                        msg TEXT NOT NULL
                    )
                    """);
            st.execute("""
                    INSERT INTO app_logs (id, created_at, level, msg)
                    SELECT g,
                           TIMESTAMPTZ '2026-01-01 00:00:00+00' + (g * INTERVAL '1 second'),
                           CASE WHEN g % 500 = 0 THEN 'ERROR' ELSE 'INFO' END,
                           'req-' || g || ' user-action-' || (g % 997)
                    FROM generate_series(1, """ + rowCount + ") g");
            st.execute("CREATE INDEX idx_logs_created_btree ON app_logs USING btree (created_at)");
            st.execute("CREATE INDEX idx_logs_created_brin  ON app_logs USING brin (created_at) WITH (pages_per_range = 32)");
            st.execute("ANALYZE app_logs");
        }

        long tableBytes = relationSize(conn, "app_logs");
        long btreeBytes = relationSize(conn, "idx_logs_created_btree");
        long brinBytes = relationSize(conn, "idx_logs_created_brin");

        String rangePredicate = "created_at >= TIMESTAMPTZ '2026-01-01 12:00:00+00' AND created_at < TIMESTAMPTZ '2026-01-01 12:05:00+00'";

        // Compare by temporarily enabling/disabling seqscan/index hint using BEGIN/SET LOCAL or explicit index visibility
        String btreePlan;
        double btreeMs;
        try (Statement st = conn.createStatement()) {
            st.execute("BEGIN");
            st.execute("SET LOCAL enable_bitmapscan = off");
            var plan = explain(conn, "SELECT count(*) FROM app_logs WHERE " + rangePredicate);
            btreePlan = plan.plan();
            btreeMs = plan.execMs();
            st.execute("ROLLBACK");
        }

        // Drop btree cleanly inside test/demo or evaluate BRIN after dropping btree
        String brinPlan;
        double brinMs;
        try (Statement st = conn.createStatement()) {
            st.execute("DROP INDEX idx_logs_created_btree");
            var plan = explain(conn, "SELECT count(*) FROM app_logs WHERE " + rangePredicate);
            brinPlan = plan.plan();
            brinMs = plan.execMs();
        }

        return new BrinVsBtreeComparison(rowCount, tableBytes, btreeBytes, brinBytes, btreeMs, brinMs, brinPlan);
    }

    public static List<SpecializedIndexCheck> demonstrateGinPartialAndExpression(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE EXTENSION IF NOT EXISTS pg_trgm");
            st.execute("DROP TABLE IF EXISTS users_docs");
            st.execute("""
                    CREATE TABLE users_docs (
                        id BIGINT PRIMARY KEY,
                        email TEXT NOT NULL,
                        status TEXT NOT NULL,
                        bio TEXT NOT NULL,
                        bio_tsv TSVECTOR GENERATED ALWAYS AS (to_tsvector('english', bio)) STORED
                    )
                    """);
            st.execute("""
                    INSERT INTO users_docs (id, email, status, bio)
                    SELECT g,
                           'User.' || g || '@Example.com',
                           CASE WHEN g <= 150 THEN 'PENDING_REVIEW' ELSE 'ACTIVE' END,
                           CASE WHEN g = 12345 THEN 'senior distributed postgresql architect payment gateway'
                                ELSE 'backend engineer working on java service module ' || md5(g::text) END
                    FROM generate_series(1, 30000) g
                    """);
            st.execute("CREATE INDEX idx_users_email_lower ON users_docs (lower(email))");
            st.execute("CREATE INDEX idx_users_pending_partial ON users_docs (id) WHERE status = 'PENDING_REVIEW'");
            st.execute("CREATE INDEX idx_users_bio_trgm_gin ON users_docs USING gin (bio gin_trgm_ops)");
            st.execute("CREATE INDEX idx_users_bio_fts_gin ON users_docs USING gin (bio_tsv)");
            st.execute("CREATE INDEX idx_users_status_hash ON users_docs USING hash (status)");
            st.execute("ANALYZE users_docs");
        }

        List<SpecializedIndexCheck> checks = new ArrayList<>();

        var trgmBefore = explain(conn, "SELECT id, email FROM users_docs WHERE bio LIKE '%postgresql arch%'");
        checks.add(new SpecializedIndexCheck("GIN pg_trgm (LIKE '%postgresql arch%')",
                relationSize(conn, "idx_users_bio_trgm_gin"), trgmBefore.plan(), trgmBefore.execMs()));

        var fts = explain(conn, "SELECT id FROM users_docs WHERE bio_tsv @@ to_tsquery('english', 'distributed & architect')");
        checks.add(new SpecializedIndexCheck("GIN Full-Text Search (tsvector @@ to_tsquery)",
                relationSize(conn, "idx_users_bio_fts_gin"), fts.plan(), fts.execMs()));

        var expr = explain(conn, "SELECT id, email FROM users_docs WHERE lower(email) = 'user.12345@example.com'");
        checks.add(new SpecializedIndexCheck("Expression Index lower(email)",
                relationSize(conn, "idx_users_email_lower"), expr.plan(), expr.execMs()));

        var partial = explain(conn, "SELECT id FROM users_docs WHERE status = 'PENDING_REVIEW' AND id = 42");
        long fullStatusIdxSize = relationSize(conn, "idx_users_status_hash");
        checks.add(new SpecializedIndexCheck("Partial Index (WHERE status='PENDING_REVIEW') [vs fullHash=" + fullStatusIdxSize + "B]",
                relationSize(conn, "idx_users_pending_partial"), partial.plan(), partial.execMs()));

        return checks;
    }

    private record PlanResult(String plan, double execMs) {
    }

    private static PlanResult explain(Connection conn, String sql) throws SQLException {
        List<String> lines = new ArrayList<>();
        double execMs = 0.0;
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("EXPLAIN (ANALYZE, BUFFERS) " + sql)) {
            while (rs.next()) {
                String line = rs.getString(1);
                lines.add(line);
                if (line.startsWith("Execution Time:")) {
                    String num = line.replace("Execution Time:", "").replace("ms", "").trim();
                    execMs = Double.parseDouble(num);
                }
            }
        }
        String joined = String.join("\n    ", lines.stream().limit(10).toList());
        return new PlanResult(joined, execMs);
    }

    private static long relationSize(Connection conn, String name) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT pg_relation_size('" + name + "'::regclass)")) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
