package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

class VacuumLabTest {

    private static EmbeddedPostgres pg;

    @BeforeAll
    static void startPg() throws Exception {
        pg = EmbeddedPostgres.builder().start();
    }

    @AfterAll
    static void stopPg() throws Exception {
        if (pg != null) {
            pg.close();
        }
    }

    @Test
    void provesStaleTransactionBlocksVacuumAndVacuumFullReclaimsDisk() throws Exception {
        try (Connection setup = pg.getPostgresDatabase().getConnection()) {
            VacuumBloatLab.setupTable(setup, 4_000);
        }

        VacuumBloatLab.BloatSnapshot baseline;
        try (Connection staleTx = pg.getPostgresDatabase().getConnection();
             Connection worker = pg.getPostgresDatabase().getConnection()) {
            baseline = VacuumBloatLab.measure(worker);
            assertThat(baseline.deadTupleCount()).isZero();

            // Open long-running REPEATABLE READ snapshot BEFORE bulk updates
            staleTx.setAutoCommit(false);
            staleTx.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            try (Statement st = staleTx.createStatement()) {
                st.executeQuery("SELECT COUNT(*) FROM bloat_orders").close();
            }

            VacuumBloatLab.performBulkUpdates(worker, 9);
            var bloated = VacuumBloatLab.measure(worker);
            assertThat(bloated.heapBytes()).isGreaterThan(baseline.heapBytes() * 5);
            assertThat(bloated.deadTupleCount()).isGreaterThan(25_000L);

            // Plain VACUUM cannot reclaim tuples newer than staleTx's snapshot!
            VacuumBloatLab.runPlainVacuum(worker);
            var blocked = VacuumBloatLab.measure(worker);
            assertThat(blocked.deadTupleCount()).isGreaterThan(25_000L);

            // Releasing staleTx allows VACUUM to turn dead tuples into reusable FSM freeSpace
            staleTx.commit();
            VacuumBloatLab.runPlainVacuum(worker);
            var afterPlainVacuum = VacuumBloatLab.measure(worker);
            assertThat(afterPlainVacuum.deadTupleCount()).isZero();
            assertThat(afterPlainVacuum.freeSpaceBytes()).isGreaterThan(baseline.heapBytes() * 3);
            assertThat(afterPlainVacuum.heapBytes()).isGreaterThan(baseline.heapBytes() * 5);

            // VACUUM FULL + FREEZE returns disk blocks to OS and resets XID age
            VacuumBloatLab.runVacuumFull(worker);
            VacuumBloatLab.runVacuumFreeze(worker);
            var compacted = VacuumBloatLab.measure(worker);
            assertThat(compacted.heapBytes()).isLessThanOrEqualTo((long) (baseline.heapBytes() * 1.1));
            assertThat(compacted.deadTupleCount()).isZero();
            assertThat(compacted.relFrozenXidAge()).isLessThan(bloated.relFrozenXidAge());
        }
    }
}
