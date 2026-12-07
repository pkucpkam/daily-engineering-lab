package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.sql.Connection;
import java.sql.Statement;

/**
 * Demonstrates multi-version tuples (xmin/xmax) across 3 concurrent connections:
 * Reader (REPEATABLE READ) vs Reader (READ COMMITTED) vs Writer (uncommitted -> committed),
 * plus the exception where a reader's AccessShareLock blocks ALTER TABLE (AccessExclusiveLock).
 */
public final class MvccLabRunner {

    private MvccLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-08: PostgreSQL MVCC (xmin, xmax, snapshot) Lab ===");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            try (Connection setup = pg.getPostgresDatabase().getConnection()) {
                MvccSnapshotLab.setupAccount(setup);
                System.out.println("[1] Initial tuple: " + MvccSnapshotLab.inspectPageZero(setup));
            }

            try (Connection readerRr = pg.getPostgresDatabase().getConnection();
                 Connection readerRc = pg.getPostgresDatabase().getConnection();
                 Connection writer = pg.getPostgresDatabase().getConnection()) {

                readerRr.setAutoCommit(false);
                readerRr.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
                int rrBefore = MvccSnapshotLab.readBalance(readerRr);
                String rrSnap = MvccSnapshotLab.currentSnapshot(readerRr);

                readerRc.setAutoCommit(false);
                readerRc.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
                int rcBefore = MvccSnapshotLab.readBalance(readerRc);
                String rcSnap1 = MvccSnapshotLab.currentSnapshot(readerRc);

                // Writer updates row id=1 WITHOUT committing yet
                writer.setAutoCommit(false);
                long writerXid = MvccSnapshotLab.currentXactId(writer);
                try (Statement st = writer.createStatement()) {
                    st.executeUpdate("UPDATE mvcc_accounts SET balance = 1500 WHERE id = 1");
                }

                System.out.println("[2] While Writer (xid=" + writerXid + ") is UNCOMMITTED:");
                System.out.println("  Physical tuples: " + MvccSnapshotLab.inspectPageZero(readerRc));
                System.out.println("  READ COMMITTED reader still sees balance=" + MvccSnapshotLab.readBalance(readerRc) + " (NO blocking!)");
                System.out.println("  REPEATABLE READ reader sees balance=" + MvccSnapshotLab.readBalance(readerRr) + " (snap=" + rrSnap + ")");

                writer.commit();
                System.out.println("\n[3] After Writer COMMITS:");
                int rcAfter = MvccSnapshotLab.readBalance(readerRc);
                String rcSnap2 = MvccSnapshotLab.currentSnapshot(readerRc);
                int rrAfter = MvccSnapshotLab.readBalance(readerRr);
                System.out.println("  READ COMMITTED reader takes NEW snapshot (" + rcSnap1 + " -> " + rcSnap2 + ") -> balance=" + rcAfter);
                System.out.println("  REPEATABLE READ reader keeps FIRST snapshot (" + rrSnap + ") -> balance=" + rrAfter);
                System.out.println("  Physical tuples post-commit: " + MvccSnapshotLab.inspectPageZero(readerRc));
                System.out.println("  Summary before=(RC:" + rcBefore + ", RR:" + rrBefore + ") after=(RC:" + rcAfter + ", RR:" + rrAfter + ")");

                // [4] When DOES a reader block a writer? DDL AccessExclusiveLock queued behind AccessShareLock!
                try (Statement ddlSt = writer.createStatement()) {
                    ddlSt.execute("SET LOCAL lock_timeout = '80ms'");
                    try {
                        ddlSt.execute("ALTER TABLE mvcc_accounts ADD COLUMN note TEXT DEFAULT ''");
                    } catch (Exception expected) {
                        System.out.println("\n[4] Reader holding AccessShareLock blocked ALTER TABLE writer: " + expected.getMessage().lines().findFirst().orElse(""));
                    }
                    writer.rollback();
                }

                readerRc.commit();
                readerRr.commit();
            }
        }
    }
}
