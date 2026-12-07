package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.sql.Connection;
import java.sql.Statement;

/**
 * Generates ~10x table/index bloat, shows an open REPEATABLE READ transaction pinning OldestXmin
 * so plain VACUUM cannot clean dead tuples, then demonstrates FSM reclamation vs VACUUM FULL + FREEZE.
 */
public final class VacuumLabRunner {

    private VacuumLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-09: PostgreSQL VACUUM, Autovacuum & Bloat Lab ===");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            try (Connection conn = pg.getPostgresDatabase().getConnection()) {
                VacuumBloatLab.setupTable(conn, 5_000);
                System.out.println("[1] Baseline (5,000 live rows): " + VacuumBloatLab.measure(conn));

                VacuumBloatLab.performBulkUpdates(conn, 10);
                System.out.println("[2] After 10 non-HOT UPDATE rounds: " + VacuumBloatLab.measure(conn));
            }

            // Hold an idle-in-transaction REPEATABLE READ snapshot pinning OldestXmin before updates commit?
            // Note: pinning BEFORE updates ensures OldestXmin precedes all dead tuples!
            // Re-run a clean sequence showing an old snapshot blocking reclamation of subsequent updates:
            try (Connection admin = pg.getPostgresDatabase().getConnection()) {
                VacuumBloatLab.setupTable(admin, 5_000);
            }

            try (Connection staleTx = pg.getPostgresDatabase().getConnection();
                 Connection worker = pg.getPostgresDatabase().getConnection()) {
                staleTx.setAutoCommit(false);
                staleTx.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
                try (Statement st = staleTx.createStatement()) {
                    // Snapshot pinned BEFORE worker updates!
                    st.executeQuery("SELECT COUNT(*) FROM bloat_orders").close();
                }

                VacuumBloatLab.performBulkUpdates(worker, 10);
                var bloated = VacuumBloatLab.measure(worker);
                System.out.println("[3a] Bloated with stale REPEATABLE READ tx still open: " + bloated);

                VacuumBloatLab.runPlainVacuum(worker);
                var vacuumBlocked = VacuumBloatLab.measure(worker);
                System.out.println("[3b] After VACUUM while stale tx OPEN (cannot reclaim!): " + vacuumBlocked);

                staleTx.commit(); // Release OldestXmin!

                VacuumBloatLab.runPlainVacuum(worker);
                var vacuumAfterCommit = VacuumBloatLab.measure(worker);
                System.out.println("[4] After closing stale tx + plain VACUUM (FSM freeSpace jumps, heapBytes unchanged!): " + vacuumAfterCommit);

                VacuumBloatLab.runVacuumFull(worker);
                VacuumBloatLab.runVacuumFreeze(worker);
                var compacted = VacuumBloatLab.measure(worker);
                System.out.println("[5] After VACUUM FULL + FREEZE (disk reclaimed + XID age reset): " + compacted);
            }
        }
    }
}
