package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

class CompositeCoveringLabTest {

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
    void coveringIndexWithIncludeAchievesZeroHeapFetchIndexOnlyScanAndEliminatesSort() throws Exception {
        try (Connection conn = pg.getPostgresDatabase().getConnection()) {
            CompositeCoveringLab.seedOrdersTable(conn, 40_000);
            var plans = CompositeCoveringLab.compareBeforeAndAfterCoveringIndex(conn);
            assertThat(plans).hasSize(4);

            // Baseline hits Seq Scan + Sort
            String baseline = String.join("\n", plans.get(0).lines());
            assertThat(baseline).contains("Seq Scan").contains("Sort");

            // Trailing column query ignores (merchant_id, status, created_at) -> Seq Scan
            String trailing = String.join("\n", plans.get(2).lines());
            assertThat(trailing).contains("Seq Scan").doesNotContain("idx_mo_comp");

            // Covering index with INCLUDE achieves Index Only Scan, Heap Fetches: 0, no Sort
            String covering = String.join("\n", plans.get(3).lines());
            assertThat(covering)
                    .contains("Index Only Scan")
                    .contains("Heap Fetches: 0")
                    .doesNotContain("Sort Key:");
        }
    }

    @Test
    void extraIndexesAmplifyWalBytesDuringBulkInsert() throws Exception {
        try (Connection conn = pg.getPostgresDatabase().getConnection()) {
            var writes = CompositeCoveringLab.measureWriteCost(conn, 15_000);
            assertThat(writes).hasSize(2);
            assertThat(writes.get(1).walBytesGenerated())
                    .as("6 indexes must generate dramatically more WAL bytes than 1 index")
                    .isGreaterThan(writes.get(0).walBytesGenerated() * 2);
        }
    }
}
