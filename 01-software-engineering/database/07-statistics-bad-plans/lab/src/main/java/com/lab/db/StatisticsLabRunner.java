package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.sql.Connection;

/**
 * Observes stale statistics before/after ANALYZE, correlated columns before/after CREATE STATISTICS,
 * and prepared statement generic plan behavior on skewed tenants.
 */
public final class StatisticsLabRunner {

    private StatisticsLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-07: PostgreSQL Statistics, Extended Stats & Bad Plans Lab ===");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start();
             Connection conn = pg.getPostgresDatabase().getConnection()) {

            StatisticsBadPlansLab.setupInitialSmallSeed(conn);
            StatisticsBadPlansLab.bulkLoadSkewedDataWithoutAnalyze(conn);

            String correlatedSql = "SELECT id, payload FROM skewed_events WHERE country = 'VN' AND city = 'HCMC'";

            var stale = StatisticsBadPlansLab.explainAnalyze(conn,
                    "[1a] BEFORE ANALYZE (50,100 rows present, pg_stats still thinks 100 rows!)", correlatedSql);
            printEstimate(stale);

            StatisticsBadPlansLab.runAnalyze(conn);
            System.out.println("[pg_stats after ANALYZE] " + StatisticsBadPlansLab.inspectPgStatsSummary(conn) + "\n");

            var afterAnalyze = StatisticsBadPlansLab.explainAnalyze(conn,
                    "[1b] AFTER ANALYZE (independence assumption multiplies P(VN) * P(HCMC))", correlatedSql);
            printEstimate(afterAnalyze);

            StatisticsBadPlansLab.createExtendedStatsAndAnalyze(conn);
            var afterExt = StatisticsBadPlansLab.explainAnalyze(conn,
                    "[1c] AFTER CREATE STATISTICS (dependencies, mcv) + ANALYZE", correlatedSql);
            printEstimate(afterExt);

            // Part 2: Prepared statement generic vs custom plan cache behavior
            int[] mixedSequence = {2, 3, 4, 5, 6, 7, 1};
            var autoStats = StatisticsBadPlansLab.exercisePreparedPlanCache(conn, mixedSequence, "auto");
            System.out.println("[2a] pg_prepared_statements (plan_cache_mode=auto after 7 calls): " + autoStats);

            String whaleAuto = StatisticsBadPlansLab.explainGenericVsCustomForWhaleTenant(conn, "auto");
            System.out.println("[2b] Whale tenant_id=1 (90% table!) under auto plan cache:\n  "
                    + whaleAuto.replace("\n", "\n  ") + "\n");

            String whaleCustom = StatisticsBadPlansLab.explainGenericVsCustomForWhaleTenant(conn, "force_custom_plan");
            System.out.println("[2c] Whale tenant_id=1 under force_custom_plan:\n  "
                    + whaleCustom.replace("\n", "\n  ") + "\n");
        }
    }

    private static void printEstimate(StatisticsBadPlansLab.PlanEstimate est) {
        System.out.println(est.label() + ":");
        System.out.println("  estRows=" + est.estimatedRows() + " vs actualRows=" + est.actualRows()
                + " | root=" + est.firstNode() + "\n");
    }
}
