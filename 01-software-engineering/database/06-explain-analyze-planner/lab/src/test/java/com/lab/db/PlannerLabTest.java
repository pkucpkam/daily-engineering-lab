package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

class PlannerLabTest {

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
    void verifiesJoinAlgorithmsAndSlowQueryFixes() throws Exception {
        try (Connection conn = pg.getPostgresDatabase().getConnection()) {
            PlannerLab.setupDataset(conn, 15_000, 50_000);
            PlannerLab.applyFix(conn,
                    "CREATE INDEX idx_orders_cust ON planner_orders (customer_id)",
                    "ANALYZE planner_orders");

            var nested = PlannerLab.explainAnalyze(conn, "nested",
                    "SELECT o.id, c.email FROM planner_orders o JOIN planner_customers c ON c.id = o.customer_id WHERE o.id <= 15");
            assertThat(nested.fullPlan()).contains("Nested Loop");

            var hash = PlannerLab.explainAnalyze(conn, "hash",
                    "SELECT c.tier, COUNT(*) FROM planner_orders o JOIN planner_customers c ON c.id = o.customer_id GROUP BY c.tier");
            assertThat(hash.fullPlan()).contains("Hash Join");

            var merge = PlannerLab.explainAnalyze(conn, "merge",
                    "SELECT o.id, c.tier FROM planner_orders o JOIN planner_customers c ON c.id = o.customer_id ORDER BY c.id LIMIT 200",
                    "SET LOCAL enable_hashjoin = off");
            assertThat(merge.fullPlan()).contains("Merge Join");

            // Q1: Expression index
            var q1Before = PlannerLab.explainAnalyze(conn, "q1b",
                    "SELECT id FROM planner_customers WHERE lower(email) = 'user42@example.com'");
            var q1After = PlannerLab.explainAnalyze(conn, "q1a",
                    "SELECT id FROM planner_customers WHERE lower(email) = 'user42@example.com'",
                    "CREATE INDEX idx_cust_lower_email ON planner_customers (lower(email))",
                    "ANALYZE planner_customers");
            assertThat(q1Before.fullPlan()).contains("Seq Scan");
            assertThat(q1After.fullPlan()).contains("Index");
            assertThat(q1After.totalBuffers()).isLessThan(q1Before.totalBuffers());

            // Q2: Filter + ORDER BY LIMIT
            var q2Before = PlannerLab.explainAnalyze(conn, "q2b",
                    "SELECT id FROM planner_orders WHERE status = 'PAID' ORDER BY created_at DESC LIMIT 20");
            var q2After = PlannerLab.explainAnalyze(conn, "q2a",
                    "SELECT id FROM planner_orders WHERE status = 'PAID' ORDER BY created_at DESC LIMIT 20",
                    "CREATE INDEX idx_orders_status_created ON planner_orders (status, created_at DESC)",
                    "ANALYZE planner_orders");
            assertThat(q2Before.fullPlan()).contains("Sort");
            assertThat(q2After.fullPlan()).contains("Index Scan").doesNotContain("Sort Key:");
            assertThat(q2After.totalBuffers()).isLessThan(q2Before.totalBuffers());

            // Q3: OFFSET vs Keyset
            PlannerLab.applyFix(conn,
                    "CREATE INDEX idx_orders_created_id ON planner_orders (created_at, id)",
                    "ANALYZE planner_orders");
            var q3Before = PlannerLab.explainAnalyze(conn, "q3b",
                    "SELECT id, created_at FROM planner_orders ORDER BY created_at, id OFFSET 40000 LIMIT 20");
            var q3After = PlannerLab.explainAnalyze(conn, "q3a",
                    "SELECT id, created_at FROM planner_orders WHERE (created_at, id) > (TIMESTAMPTZ '2026-01-01 11:06:40Z', 40000) ORDER BY created_at, id LIMIT 20");
            assertThat(q3After.totalBuffers()).isLessThan(q3Before.totalBuffers() / 10);

            // Q5: work_mem temp spill eliminated
            var q5Spill = PlannerLab.explainAnalyze(conn, "q5b",
                    "SELECT o.id, c.email FROM planner_orders o JOIN planner_customers c ON c.id = o.customer_id WHERE c.tier = 'STANDARD'",
                    "SET LOCAL work_mem = '64kB'");
            var q5Ram = PlannerLab.explainAnalyze(conn, "q5a",
                    "SELECT o.id, c.email FROM planner_orders o JOIN planner_customers c ON c.id = o.customer_id WHERE c.tier = 'STANDARD'",
                    "SET LOCAL work_mem = '16MB'");
            assertThat(q5Spill.fullPlan()).contains("temp");
            assertThat(q5Ram.fullPlan()).contains("Batches: 1").doesNotContain("temp");
        }
    }
}
