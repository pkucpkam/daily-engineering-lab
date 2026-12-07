package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StorageLabTest {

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
    void updateAppendsNewTupleAndLinksCtidOnSamePage() throws Exception {
        try (Connection conn = pg.getPostgresDatabase().getConnection()) {
            StoragePageLab.ensurePageInspectExtension(conn);

            List<StoragePageLab.HeapItemView> before = StoragePageLab.inspectUpdateTupleVersions(conn, false);
            assertThat(before).hasSize(1);
            assertThat(before.get(0).tXmax()).isZero();
            assertThat(before.get(0).tCtid()).isEqualTo("(0,1)");

            List<StoragePageLab.HeapItemView> after = StoragePageLab.inspectUpdateTupleVersions(conn, true);
            assertThat(after).hasSize(2);
            // Old tuple gets valid xmax and ctid forwarding to (0,2)
            assertThat(after.get(0).tXmax()).isPositive();
            assertThat(after.get(0).tCtid()).isEqualTo("(0,2)");
            // New tuple has newer xmin and xmax = 0
            assertThat(after.get(1).tXmin()).isGreaterThan(after.get(0).tXmin());
            assertThat(after.get(1).tXmax()).isZero();
            assertThat(after.get(1).tCtid()).isEqualTo("(0,2)");
        }
    }

    @Test
    void lowerFillfactorDramaticallyIncreasesHotUpdates() throws Exception {
        try (Connection conn = pg.getPostgresDatabase().getConnection()) {
            StoragePageLab.HotUpdateComparison cmp = StoragePageLab.compareFillfactorHotUpdates(conn);
            assertThat(cmp.fillfactor70HotUpdates()).isEqualTo(125);
            assertThat(cmp.fillfactor70HotUpdates()).isGreaterThan(cmp.fullPageHotUpdates());
        }
    }

    @Test
    void largePayloadSpillsOutOfMain8KbHeapToToastTable() throws Exception {
        try (Connection conn = pg.getPostgresDatabase().getConnection()) {
            StoragePageLab.ToastInspectionResult toast = StoragePageLab.inspectToastBehavior(conn);
            assertThat(toast.payloadChars()).isEqualTo(38_400);
            assertThat(toast.mainHeapBytes()).isEqualTo(8_192L);
            assertThat(toast.toastTableBytes()).isGreaterThan(toast.mainHeapBytes());
        }
    }
}
