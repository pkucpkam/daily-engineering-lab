package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

class BtreeLabTest {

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
    void plannerSwitchesAcrossIndexScanBitmapScanSeqScanAndIndexOnlyScanAfterVacuum() throws Exception {
        try (Connection conn = pg.getPostgresDatabase().getConnection()) {
            BtreeInternalsLab.setupDataset(conn, 50_000);

            var meta = BtreeInternalsLab.inspectBtreeMeta(conn, "idx_events_category");
            assertThat(meta.pageSize()).isEqualTo(8_192);
            assertThat(meta.treeLevel()).isGreaterThanOrEqualTo(1);

            // 1 row PK -> Index Scan
            var pkLookup = BtreeInternalsLab.explainAnalyze(conn, "pk",
                    "SELECT id, category, payload FROM events_btree WHERE id = 42");
            assertThat(String.join("\n", pkLookup.planLines())).contains("Index Scan");

            // ~20% rows -> Bitmap Heap Scan
            var bitmap = BtreeInternalsLab.explainAnalyze(conn, "bitmap",
                    "SELECT id, payload FROM events_btree WHERE category = 1");
            assertThat(String.join("\n", bitmap.planLines())).contains("Bitmap");

            // ~60% rows -> Seq Scan (planner ignores index!)
            var seq = BtreeInternalsLab.explainAnalyze(conn, "seq",
                    "SELECT id, payload FROM events_btree WHERE category IN (1, 2, 3)");
            assertThat(String.join("\n", seq.planLines())).contains("Seq Scan");

            // Before VACUUM: Visibility Map empty -> Index Only Scan incurs Heap Fetches: 500
            var iosBefore = BtreeInternalsLab.explainAnalyze(conn, "ios-before",
                    "SELECT COUNT(*) FROM events_btree WHERE id <= 500");
            assertThat(String.join("\n", iosBefore.planLines()))
                    .contains("Index Only Scan")
                    .contains("Heap Fetches: 500");
        }

        // After closing setup connection & running VACUUM on a fresh connection -> Heap Fetches: 0!
        try (Connection conn2 = pg.getPostgresDatabase().getConnection()) {
            BtreeInternalsLab.runVacuum(conn2);
            var iosAfter = BtreeInternalsLab.explainAnalyze(conn2, "ios-after",
                    "SELECT COUNT(*) FROM events_btree WHERE id <= 500");
            assertThat(String.join("\n", iosAfter.planLines()))
                    .contains("Index Only Scan")
                    .contains("Heap Fetches: 0");
        }
    }
}
