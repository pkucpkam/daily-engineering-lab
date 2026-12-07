package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import javax.sql.DataSource;
import java.sql.Connection;

/**
 * Runner inspecting PostgreSQL WAL parameters, pg_current_wal_lsn() growth across DML + CHECKPOINT,
 * and benchmarking synchronous_commit=on vs synchronous_commit=off TPS.
 */
public final class WalLabRunner {

    private WalLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-02: PostgreSQL WAL, Checkpoint & Durability Lab ===");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder()
                .setServerConfig("fsync", "on")
                .setServerConfig("synchronous_commit", "on")
                .setServerConfig("full_page_writes", "on")
                .start()) {
            DataSource ds = pg.getPostgresDatabase();
            try (Connection conn = ds.getConnection()) {
                WalDurabilityLab.WalSettingsSnapshot settings = WalDurabilityLab.readWalSettings(conn);
                System.out.println("[1] PostgreSQL Durability Settings: " + settings + "\n");

                WalDurabilityLab.WalLsnObservation walObs = WalDurabilityLab.observeWalLsnAndCheckpoint(conn);
                System.out.println("[2] WAL LSN Growth & CHECKPOINT:");
                System.out.printf("  Before 2,000 inserts : %s%n", walObs.lsnBefore());
                System.out.printf("  After  2,000 inserts : %s (generated %,d WAL bytes)%n",
                        walObs.lsnAfterInserts(), walObs.insertWalBytes());
                System.out.printf("  After  CHECKPOINT    : %s (total %,d WAL bytes incl. checkpoint record)%n%n",
                        walObs.lsnAfterCheckpoint(), walObs.totalWalBytes());
            }

            System.out.println("[3] Small Transaction COMMIT Throughput (4 threads x 120 auto-commit tx = 480 COMMITs, fsync=on):");
            for (WalDurabilityLab.CommitThroughputResult r :
                    WalDurabilityLab.benchmarkSyncCommitOnVsOff(ds, 4, 120)) {
                System.out.printf("  synchronous_commit = %-3s | %,5d commits | %5d ms | %,8.1f TPS%n",
                        r.syncCommitMode(), r.totalCommits(), r.elapsedMs(), r.tps());
            }
        }
    }
}
