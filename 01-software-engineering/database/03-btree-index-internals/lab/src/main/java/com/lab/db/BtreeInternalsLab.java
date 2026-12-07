package com.lab.db;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Inspects PostgreSQL B+Tree metadata via pageinspect (bt_metap) and observes
 * planner transitions across Seq Scan, Bitmap Heap Scan, Index Scan, and Index-Only Scan
 * before and after VACUUM updates the Visibility Map.
 */
public final class BtreeInternalsLab {

    private BtreeInternalsLab() {
    }

    public record BtreeMetaView(long rootBlock, int treeLevel, int fastRoot, int pageSize) {
    }

    public record ExplainObservation(String label, List<String> planLines) {
    }

    public static void setupDataset(Connection conn, int rowCount) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE EXTENSION IF NOT EXISTS pageinspect");
            st.execute("DROP TABLE IF EXISTS events_btree");
            st.execute("""
                    CREATE TABLE events_btree (
                        id BIGINT PRIMARY KEY,
                        category INT NOT NULL,
                        region INT NOT NULL,
                        payload TEXT
                    )
                    """);
            st.execute("""
                    INSERT INTO events_btree (id, category, region, payload)
                    SELECT g,
                           CASE WHEN g <= 10 THEN 999 ELSE (g % 5) END,
                           g % 100,
                           repeat('a', 80)
                    FROM generate_series(1, """ + rowCount + ") g");
            st.execute("CREATE INDEX idx_events_category ON events_btree (category)");
            st.execute("ANALYZE events_btree");
        }
    }

    public static BtreeMetaView inspectBtreeMeta(Connection conn, String indexName) throws SQLException {
        String sql = "SELECT root, level, fastroot, pagesize FROM bt_metap('" + indexName + "'), page_header(get_raw_page('" + indexName + "', 0))";
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return new BtreeMetaView(
                    rs.getLong("root"),
                    rs.getInt("level"),
                    rs.getInt("fastroot"),
                    rs.getInt("pagesize"));
        }
    }

    public static ExplainObservation explainAnalyze(Connection conn, String label, String query) throws SQLException {
        List<String> lines = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("EXPLAIN (ANALYZE, BUFFERS) " + query)) {
            while (rs.next()) {
                lines.add(rs.getString(1));
            }
        }
        return new ExplainObservation(label, lines);
    }

    public static void runVacuum(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("VACUUM (FREEZE) events_btree");
            st.execute("ANALYZE events_btree");
        }
    }

    public static String readVisibilityStats(Connection conn) throws SQLException {
        String diag = """
                SELECT c.relpages, c.relallvisible,
                       (SELECT to_hex(t_infomask) FROM heap_page_items(get_raw_page('events_btree',0)) LIMIT 1) AS mask_hex
                FROM pg_class c WHERE c.relname = 'events_btree'
                """;
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(diag)) {
            rs.next();
            return "relpages=" + rs.getInt(1) + ", relallvisible=" + rs.getInt(2)
                    + ", row1_infomask=0x" + rs.getString(3);
        }
    }
}
