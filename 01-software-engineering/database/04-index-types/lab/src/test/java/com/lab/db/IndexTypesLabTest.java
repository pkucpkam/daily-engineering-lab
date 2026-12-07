package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

class IndexTypesLabTest {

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
    void brinIndexIsOrdersOfMagnitudeSmallerThanBtreeAndTriggersBitmapHeapScan() throws Exception {
        try (Connection conn = pg.getPostgresDatabase().getConnection()) {
            var cmp = IndexTypesLab.compareBtreeVsBrinOnTimeSeries(conn, 100_000);
            assertThat(cmp.brinBytes()).isLessThan(cmp.btreeBytes() / 20);
            assertThat(cmp.brinPlanHeadline()).contains("Bitmap Index Scan on idx_logs_created_brin");
        }
    }

    @Test
    void ginTrigramFtsExpressionAndPartialIndexesAreAllPickedByPlanner() throws Exception {
        try (Connection conn = pg.getPostgresDatabase().getConnection()) {
            var checks = IndexTypesLab.demonstrateGinPartialAndExpression(conn);
            assertThat(checks).hasSize(4);
            assertThat(checks.get(0).planText()).contains("idx_users_bio_trgm_gin");
            assertThat(checks.get(1).planText()).contains("idx_users_bio_fts_gin");
            assertThat(checks.get(2).planText()).contains("idx_users_email_lower");
            assertThat(checks.get(3).planText()).contains("idx_users_pending_partial");
        }
    }
}
