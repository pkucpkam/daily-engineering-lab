package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.sql.Connection;

/**
 * Runs 3 Join-Algorithm comparisons + 5 slow-query diagnosis & fixes with EXPLAIN (ANALYZE, BUFFERS).
 */
public final class PlannerLabRunner {

    private PlannerLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-06: PostgreSQL EXPLAIN ANALYZE & Query Planner Lab ===");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start();
             Connection conn = pg.getPostgresDatabase().getConnection()) {
            PlannerLab.setupDataset(conn, 20_000, 80_000);
            PlannerLab.applyFix(conn,
                    "CREATE INDEX idx_orders_cust ON planner_orders (customer_id)",
                    "ANALYZE planner_orders");

            System.out.println("\n--- Part 1: Join Algorithms ---");
            printPlan(PlannerLab.explainAnalyze(conn,
                    "[Join 1] Small outer (15 rows) + indexed PK -> Nested Loop",
                    "SELECT o.id, c.email FROM planner_orders o JOIN planner_customers c ON c.id = o.customer_id WHERE o.id <= 15"));

            printPlan(PlannerLab.explainAnalyze(conn,
                    "[Join 2] Full join aggregation -> Hash Join",
                    "SELECT c.tier, COUNT(*) FROM planner_orders o JOIN planner_customers c ON c.id = o.customer_id GROUP BY c.tier"));

            printPlan(PlannerLab.explainAnalyze(conn,
                    "[Join 3] Ordered join (Hash disabled to observe sorted streams) -> Merge Join",
                    "SELECT o.id, c.tier FROM planner_orders o JOIN planner_customers c ON c.id = o.customer_id ORDER BY c.id LIMIT 500",
                    "SET LOCAL enable_hashjoin = off", "SET LOCAL enable_material = off"));

            System.out.println("\n--- Part 2: 5 Slow Queries Before vs After ---");

            // Query 1: Non-sargable lower(email)
            printPair(
                    PlannerLab.explainAnalyze(conn, "[Q1 BEFORE] lower(email) ignores B-tree(email)",
                            "SELECT id, email FROM planner_customers WHERE lower(email) = 'user42@example.com'"),
                    PlannerLab.explainAnalyze(conn, "[Q1 AFTER] Expression Index on lower(email)",
                            "SELECT id, email FROM planner_customers WHERE lower(email) = 'user42@example.com'",
                            "CREATE INDEX IF NOT EXISTS idx_cust_lower_email ON planner_customers (lower(email))",
                            "ANALYZE planner_customers"));

            // Query 2: Missing composite index -> Seq Scan + Top-N Heap Sort
            printPair(
                    PlannerLab.explainAnalyze(conn, "[Q2 BEFORE] Filter + ORDER BY DESC LIMIT 20 -> Seq Scan + Sort",
                            "SELECT id, created_at FROM planner_orders WHERE status = 'PAID' ORDER BY created_at DESC LIMIT 20"),
                    PlannerLab.explainAnalyze(conn, "[Q2 AFTER] Composite index (status, created_at DESC)",
                            "SELECT id, created_at FROM planner_orders WHERE status = 'PAID' ORDER BY created_at DESC LIMIT 20",
                            "CREATE INDEX IF NOT EXISTS idx_orders_status_created ON planner_orders (status, created_at DESC)",
                            "ANALYZE planner_orders"));

            // Query 3: Deep OFFSET pagination -> reads & discards 60,000 rows
            PlannerLab.applyFix(conn,
                    "CREATE INDEX IF NOT EXISTS idx_orders_created_id ON planner_orders (created_at, id)",
                    "ANALYZE planner_orders");
            printPair(
                    PlannerLab.explainAnalyze(conn, "[Q3 BEFORE] Deep OFFSET 60000 scans and discards 60k rows",
                            "SELECT id, created_at FROM planner_orders ORDER BY created_at, id OFFSET 60000 LIMIT 20"),
                    PlannerLab.explainAnalyze(conn, "[Q3 AFTER] Keyset Seek (created_at, id) > cursor LIMIT 20",
                            "SELECT id, created_at FROM planner_orders WHERE (created_at, id) > (TIMESTAMPTZ '2026-01-01 16:40:00Z', 60000) ORDER BY created_at, id LIMIT 20"));

            // Query 4: Misestimated join (100x+ row misestimate because function predicate hides selectivity)
            printPair(
                    PlannerLab.explainAnalyze(conn, "[Q4 BEFORE] Unanalyzed temp subset -> 100x row underestimate picks Nested Loop",
                            """
                            WITH picked AS MATERIALIZED (
                                SELECT id FROM planner_customers WHERE length(tier) > 2 AND id <= 5000
                            )
                            SELECT p.id, COUNT(o.id)
                            FROM picked p JOIN planner_orders o ON o.customer_id = p.id
                            GROUP BY p.id
                            """),
                    PlannerLab.explainAnalyze(conn, "[Q4 AFTER] Sargable filter -> Hash Join on accurate row estimate",
                            """
                            SELECT c.id, COUNT(o.id)
                            FROM planner_customers c JOIN planner_orders o ON o.customer_id = c.id
                            WHERE c.id <= 5000
                            GROUP BY c.id
                            """));

            // Query 5: Small work_mem forces Hash Join temp disk spill
            printPair(
                    PlannerLab.explainAnalyze(conn, "[Q5 BEFORE] work_mem='64kB' forces Hash Batches & Temp Spill",
                            "SELECT o.id, c.email FROM planner_orders o JOIN planner_customers c ON c.id = o.customer_id WHERE c.tier = 'STANDARD'",
                            "SET LOCAL work_mem = '64kB'"),
                    PlannerLab.explainAnalyze(conn, "[Q5 AFTER] SET LOCAL work_mem='16MB' keeps Hash Table in RAM (Batches: 1)",
                            "SELECT o.id, c.email FROM planner_orders o JOIN planner_customers c ON c.id = o.customer_id WHERE c.tier = 'STANDARD'",
                            "SET LOCAL work_mem = '16MB'"));
        }
    }

    private static void printPair(PlannerLab.PlanReport before, PlannerLab.PlanReport after) {
        printPlan(before);
        printPlan(after);
    }

    private static void printPlan(PlannerLab.PlanReport r) {
        System.out.println(r.label() + " [buffers=" + r.totalBuffers() + ", execMs=" + r.executionMs() + "]:");
        r.lines().stream().limit(8).forEach(l -> System.out.println("  " + l));
        System.out.println();
    }
}
