package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

class WalLabTest {

    private static EmbeddedPostgres pg;

    @BeforeAll
    static void startPg() throws Exception {
        pg = EmbeddedPostgres.builder()
                .setServerConfig("fsync", "on")
                .setServerConfig("synchronous_commit", "on")
                .setServerConfig("full_page_writes", "on")
                .start();
    }

    @AfterAll
    static void stopPg() throws Exception {
        if (pg != null) {
            pg.close();
        }
    }

    @Test
    void walLsnAdvancesMonotonicallyAcrossInsertsAndCheckpoint() throws Exception {
        try (Connection conn = pg.getPostgresDatabase().getConnection()) {
            var settings = WalDurabilityLab.readWalSettings(conn);
            assertThat(settings.fsync()).isEqualTo("on");
            assertThat(settings.synchronousCommit()).isEqualTo("on");

            var obs = WalDurabilityLab.observeWalLsnAndCheckpoint(conn);
            assertThat(obs.insertWalBytes()).isGreaterThan(100_000L);
            assertThat(obs.totalWalBytes()).isGreaterThanOrEqualTo(obs.insertWalBytes());
        }
    }

    @Test
    void synchronousCommitOffIsSignificantlyFasterThanOn() throws Exception {
        var results = WalDurabilityLab.benchmarkSyncCommitOnVsOff(pg.getPostgresDatabase(), 4, 60);
        var syncOn = results.get(0);
        var syncOff = results.get(1);

        assertThat(syncOn.syncCommitMode()).isEqualTo("on");
        assertThat(syncOff.syncCommitMode()).isEqualTo("off");
        assertThat(syncOff.tps()).isGreaterThan(syncOn.tps());
    }
}
