package com.lab.db;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Measures heap/index bloat via pgstattuple & pg_relation_size under bulk non-HOT updates,
 * shows long-running REPEATABLE READ transactions blocking dead-tuple reclamation by VACUUM,
 * and contrasts plain VACUUM (FSM reuse) vs VACUUM FULL (OS disk shrink) + FREEZE XID age.
 */
public final class VacuumBloatLab {

    private VacuumBloatLab() {
    }

    public record BloatSnapshot(
            long heapBytes,
            long indexBytes,
            long liveTupleCount,
            long deadTupleCount,
            long freeSpaceBytes,
            int relFrozenXidAge) {
    }

    public static void setupTable(Connection conn, int rowCount) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE EXTENSION IF NOT EXISTS pgstattuple");
            st.execute("DROP TABLE IF EXISTS bloat_orders");
            st.execute("""
                    CREATE TABLE bloat_orders (
                        id INT PRIMARY KEY,
                        seq INT NOT NULL,
                        note TEXT NOT NULL
                    ) WITH (autovacuum_enabled = false, fillfactor = 100)
                    """);
            st.execute("INSERT INTO bloat_orders SELECT g, 0, repeat('b', 180) FROM generate_series(1, " + rowCount + ") g");
            // Indexing `seq` forces non-HOT updates whenever `seq` changes, amplifying both heap and index bloat.
            st.execute("CREATE INDEX idx_bloat_seq ON bloat_orders (seq)");
        }
    }

    public static void performBulkUpdates(Connection conn, int rounds) throws SQLException {
        try (Statement st = conn.createStatement()) {
            for (int i = 0; i < rounds; i++) {
                st.executeUpdate("UPDATE bloat_orders SET seq = seq + 1");
            }
        }
    }

    public static void runPlainVacuum(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("VACUUM bloat_orders");
        }
    }

    public static void runVacuumFreeze(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("VACUUM (FREEZE) bloat_orders");
        }
    }

    public static void runVacuumFull(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("VACUUM FULL bloat_orders");
        }
    }

    public static BloatSnapshot measure(Connection conn) throws SQLException {
        String sql = """
                SELECT pg_relation_size('bloat_orders'),
                       pg_indexes_size('bloat_orders'),
                       t.tuple_count,
                       t.dead_tuple_count,
                       t.free_space,
                       age(c.relfrozenxid)
                FROM pg_class c
                CROSS JOIN pgstattuple('bloat_orders') t
                WHERE c.relname = 'bloat_orders'
                """;
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return new BloatSnapshot(
                    rs.getLong(1),
                    rs.getLong(2),
                    rs.getLong(3),
                    rs.getLong(4),
                    rs.getLong(5),
                    rs.getInt(6));
        }
    }
}
