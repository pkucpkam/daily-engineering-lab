package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

class StatisticsLabTest {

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
    void analyzeAndExtendedStatsCorrectMassiveRowMisestimates() throws Exception {
        try (Connection conn = pg.getPostgresDatabase().getConnection()) {
            StatisticsBadPlansLab.setupInitialSmallSeed(conn);
            StatisticsBadPlansLab.bulkLoadSkewedDataWithoutAnalyze(conn);

            String sql = "SELECT id, payload FROM skewed_events WHERE country = 'VN' AND city = 'HCMC'";

            var stale = StatisticsBadPlansLab.explainAnalyze(conn, "stale", sql);
            assertThat(stale.actualRows()).isEqualTo(25_000L);
            assertThat(stale.estimatedRows()).isLessThan(100L); // massive >250x underestimate before ANALYZE!

            StatisticsBadPlansLab.runAnalyze(conn);
            var singleColStats = StatisticsBadPlansLab.explainAnalyze(conn, "single-col", sql);
            // Under independence assumption, planner multiplies ~0.5 * ~0.5 -> ~12,500 instead of 25,000!
            assertThat(singleColStats.estimatedRows()).isBetween(10_000L, 16_000L);

            StatisticsBadPlansLab.createExtendedStatsAndAnalyze(conn);
            var extStats = StatisticsBadPlansLab.explainAnalyze(conn, "ext-stats", sql);
            // Extended MCV + dependency statistics converge close to 25,000!
            assertThat(extStats.estimatedRows()).isBetween(23_000L, 26_500L);

            // Verify prepared statement tracks custom/generic plans cleanly
            var cacheStats = StatisticsBadPlansLab.exercisePreparedPlanCache(
                    conn, new int[]{2, 3, 4, 5, 6, 7, 1}, "auto");
            assertThat(cacheStats).isNotEmpty();
            assertThat(cacheStats.get(0).customPlans()).isGreaterThanOrEqualTo(5L);

            // Generic plan ignores skewed value tenant_id=1 unless custom plan is used
            String whaleCustom = StatisticsBadPlansLab.explainGenericVsCustomForWhaleTenant(conn, "force_custom_plan");
            assertThat(whaleCustom).contains("Seq Scan");
        }
    }
}
