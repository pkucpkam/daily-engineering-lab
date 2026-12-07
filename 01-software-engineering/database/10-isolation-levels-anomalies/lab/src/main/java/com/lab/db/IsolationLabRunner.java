package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import javax.sql.DataSource;
import java.sql.Connection;

/**
 * Executes all PostgreSQL isolation level demonstrations:
 * Dirty Read immunity, Non-Repeatable/Phantom Read (RC vs RR), Lost Update (RMW RC vs RR 40001 vs FOR UPDATE vs Atomic SQL).
 */
public final class IsolationLabRunner {

    private IsolationLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-10: PostgreSQL Isolation Levels & Anomalies Lab ===");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();

            int dirtyRead = IsolationAnomaliesLab.testDirtyReadEvenUnderReadUncommitted(ds);
            System.out.println("[1] Dirty Read under READ_UNCOMMITTED (expected 1000, PG upgrades to RC): observed=" + dirtyRead);

            var rcPhenomena = IsolationAnomaliesLab.testNonRepeatableAndPhantom(ds, Connection.TRANSACTION_READ_COMMITTED);
            System.out.println("[2a] READ COMMITTED  : " + rcPhenomena + " (Non-repeatable & Phantom occur!)");

            var rrPhenomena = IsolationAnomaliesLab.testNonRepeatableAndPhantom(ds, Connection.TRANSACTION_REPEATABLE_READ);
            System.out.println("[2b] REPEATABLE READ : " + rrPhenomena + " (PG Snapshot Isolation blocks BOTH!)");

            var lostRc = IsolationAnomaliesLab.testReadModifyWrite(ds, Connection.TRANSACTION_READ_COMMITTED, false);
            System.out.println("[3a] RMW READ COMMITTED              : " + lostRc + " (+100 LOST, expected 1300!)");

            var lostRr = IsolationAnomaliesLab.testReadModifyWrite(ds, Connection.TRANSACTION_REPEATABLE_READ, false);
            System.out.println("[3b] RMW REPEATABLE READ (First-Committer-Wins): " + lostRr + " (SQLSTATE 40001 prevents corruption!)");

            var fixedForUpdate = IsolationAnomaliesLab.testReadModifyWrite(ds, Connection.TRANSACTION_READ_COMMITTED, true);
            System.out.println("[3c] RMW READ COMMITTED + FOR UPDATE : " + fixedForUpdate + " (final=1300, lossless!)");

            int atomicResult = IsolationAnomaliesLab.testAtomicSqlUpdateUnderReadCommitted(ds);
            System.out.println("[3d] Atomic SQL UPDATE under RC (EPQ): finalAmount=" + atomicResult + " (final=1300, lossless!)");
        }
    }
}
