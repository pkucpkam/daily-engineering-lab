package com.lab.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Inspects real PostgreSQL 8KB page layout, tuple headers (t_xmin, t_xmax, t_ctid, lp_len),
 * HOT updates under fillfactor=100 vs fillfactor=70, and out-of-line TOAST storage.
 */
public final class StoragePageLab {

    private StoragePageLab() {
    }

    public record HeapItemView(
            int lp,
            int lpFlags,
            int lpLen,
            long tXmin,
            long tXmax,
            String tCtid,
            int tInfomask,
            int tInfomask2) {
    }

    public record HotUpdateComparison(
            long fullPageHotUpdates,
            long fullPageNonHotUpdates,
            long fillfactor70HotUpdates,
            long fillfactor70NonHotUpdates) {
    }

    public record ToastInspectionResult(
            long mainHeapBytes,
            long toastTableBytes,
            int payloadChars,
            String toastRelName) {
    }

    public static void ensurePageInspectExtension(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE EXTENSION IF NOT EXISTS pageinspect");
        }
    }

    /**
     * Inserts a row, reads page 0 items via pageinspect, updates it, and reads page 0 again
     * to prove UPDATE creates a new tuple version and links t_ctid from (0,1) -> (0,2).
     */
    public static List<HeapItemView> inspectUpdateTupleVersions(Connection conn, boolean runUpdate) throws SQLException {
        try (Statement st = conn.createStatement()) {
            if (!runUpdate) {
                st.execute("DROP TABLE IF EXISTS demo_orders");
                st.execute("""
                        CREATE TABLE demo_orders (
                            id INT PRIMARY KEY,
                            status TEXT,
                            amount INT
                        )
                        """);
                st.execute("INSERT INTO demo_orders (id, status, amount) VALUES (1, 'PENDING', 100)");
            } else {
                st.execute("UPDATE demo_orders SET status = 'PAID', amount = 250 WHERE id = 1");
            }
        }
        return readPageItems(conn, "demo_orders", 0);
    }

    public static List<HeapItemView> readPageItems(Connection conn, String tableName, int pageNo) throws SQLException {
        String sql = """
                SELECT lp, lp_flags, lp_len,
                       COALESCE(t_xmin::text::bigint, 0) AS xmin_num,
                       COALESCE(t_xmax::text::bigint, 0) AS xmax_num,
                       t_ctid::text,
                       t_infomask,
                       t_infomask2
                FROM heap_page_items(get_raw_page(?, ?))
                ORDER BY lp
                """;
        List<HeapItemView> items = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tableName);
            ps.setInt(2, pageNo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(new HeapItemView(
                            rs.getInt("lp"),
                            rs.getInt("lp_flags"),
                            rs.getInt("lp_len"),
                            rs.getLong("xmin_num"),
                            rs.getLong("xmax_num"),
                            rs.getString("t_ctid"),
                            rs.getInt("t_infomask"),
                            rs.getInt("t_infomask2")));
                }
            }
        }
        return items;
    }

    /**
     * Compares HOT (Heap-Only Tuple) updates when pages are packed 100% full vs fillfactor=70.
     * Uses padded fixed-width rows so pages fill cleanly without spilling on every insert.
     */
    public static HotUpdateComparison compareFillfactorHotUpdates(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("DROP TABLE IF EXISTS ff_100, ff_70");
            st.execute("""
                    CREATE TABLE ff_100 (
                        id INT PRIMARY KEY,
                        counter INT,
                        pad CHAR(120)
                    ) WITH (fillfactor = 100)
                    """);
            st.execute("""
                    CREATE TABLE ff_70 (
                        id INT PRIMARY KEY,
                        counter INT,
                        pad CHAR(120)
                    ) WITH (fillfactor = 70)
                    """);

            st.execute("""
                    INSERT INTO ff_100 (id, counter, pad)
                    SELECT g, 0, repeat('x', 120) FROM generate_series(1, 500) g
                    """);
            st.execute("""
                    INSERT INTO ff_70 (id, counter, pad)
                    SELECT g, 0, repeat('x', 120) FROM generate_series(1, 500) g
                    """);

            // Update ~25% of rows spread across every page (non-indexed column 'counter')
            st.execute("UPDATE ff_100 SET counter = counter + 1 WHERE id % 4 = 0");
            st.execute("UPDATE ff_70  SET counter = counter + 1 WHERE id % 4 = 0");
        }

        // Count physical HEAP_ONLY_TUPLE (0x8000 = 32768) directly from 8KB heap pages using pageinspect
        long ff100Hot = countHeapOnlyTuples(conn, "ff_100");
        long ff70Hot = countHeapOnlyTuples(conn, "ff_70");

        return new HotUpdateComparison(
                ff100Hot, 125L - ff100Hot,
                ff70Hot, 125L - ff70Hot);
    }

    private static long countHeapOnlyTuples(Connection conn, String tableName) throws SQLException {
        String sql = """
                SELECT COALESCE(SUM(
                    CASE WHEN (t_infomask2 & 32768) <> 0 THEN 1 ELSE 0 END
                ), 0)::bigint
                FROM generate_series(0, (pg_relation_size(?) / 8192)::int - 1) AS blk,
                     LATERAL heap_page_items(get_raw_page(?, blk))
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tableName);
            ps.setString(2, tableName);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    /**
     * Inserts a large JSON/text document (~40 KB, well past TOAST threshold ~2 KB) and measures
     * main heap relation size vs pg_toast_* size.
     */
    public static ToastInspectionResult inspectToastBehavior(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("DROP TABLE IF EXISTS toast_docs");
            st.execute("""
                    CREATE TABLE toast_docs (
                        id INT PRIMARY KEY,
                        payload TEXT
                    )
                    """);
            // Non-repetitive pseudo-random chars avoid extreme LZ compression shrinking under 2KB
            st.execute("""
                    INSERT INTO toast_docs (id, payload)
                    VALUES (1, (
                        SELECT string_agg(md5(g::text), '')
                        FROM generate_series(1, 1200) g
                    ))
                    """);
        }

        String sql = """
                SELECT length(payload) AS len,
                       pg_relation_size('toast_docs') AS main_bytes,
                       pg_total_relation_size(reltoastrelid) AS toast_bytes,
                       reltoastrelid::regclass::text AS toast_name
                FROM pg_class, toast_docs
                WHERE oid = 'toast_docs'::regclass
                LIMIT 1
                """;
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return new ToastInspectionResult(
                    rs.getLong("main_bytes"),
                    rs.getLong("toast_bytes"),
                    rs.getInt("len"),
                    rs.getString("toast_name"));
        }
    }

    private static long queryStat(Connection conn, String sql) throws SQLException {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
