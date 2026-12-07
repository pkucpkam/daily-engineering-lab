package com.lab.db;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Inspects PostgreSQL tuple versions (xmin, xmax, ctid, infomask) and compares snapshot acquisition
 * between READ COMMITTED and REPEATABLE READ across concurrent connections.
 */
public final class MvccSnapshotLab {

    private MvccSnapshotLab() {
    }

    public record HeapTupleVersion(short lp, long tXmin, long tXmax, String tCtid, String infomaskHex) {
    }

    public static void setupAccount(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE EXTENSION IF NOT EXISTS pageinspect");
            st.execute("DROP TABLE IF EXISTS mvcc_accounts");
            st.execute("CREATE TABLE mvcc_accounts (id INT PRIMARY KEY, owner TEXT NOT NULL, balance INT NOT NULL)");
            st.execute("INSERT INTO mvcc_accounts VALUES (1, 'Alice', 1000)");
        }
    }

    public static List<HeapTupleVersion> inspectPageZero(Connection conn) throws SQLException {
        List<HeapTupleVersion> list = new ArrayList<>();
        String sql = """
                SELECT lp, t_xmin::text::bigint, t_xmax::text::bigint, t_ctid::text, to_hex(t_infomask)
                FROM heap_page_items(get_raw_page('mvcc_accounts', 0))
                ORDER BY lp
                """;
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new HeapTupleVersion(
                        rs.getShort(1), rs.getLong(2), rs.getLong(3), rs.getString(4), rs.getString(5)));
            }
        }
        return list;
    }

    public static int readBalance(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT balance FROM mvcc_accounts WHERE id = 1")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    public static String currentSnapshot(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT pg_current_snapshot()::text")) {
            rs.next();
            return rs.getString(1);
        }
    }

    public static long currentXactId(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT pg_current_xact_id()::text::bigint")) {
            rs.next();
            return rs.getLong(1);
        }
    }
}
