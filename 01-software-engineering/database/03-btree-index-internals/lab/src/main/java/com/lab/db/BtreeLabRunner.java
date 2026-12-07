package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.sql.Connection;

/**
 * Executes B+Tree metadata inspection + 4 EXPLAIN (ANALYZE, BUFFERS) scenarios:
 * Index Scan -> Bitmap Heap Scan -> Seq Scan -> Index-Only Scan BEFORE vs AFTER VACUUM.
 */
public final class BtreeLabRunner {

    private BtreeLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-03: PostgreSQL B-Tree Internals & Scan Modes Lab ===");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            try (Connection conn = pg.getPostgresDatabase().getConnection()) {
                BtreeInternalsLab.setupDataset(conn, 60_000);
                BtreeInternalsLab.BtreeMetaView meta = BtreeInternalsLab.inspectBtreeMeta(conn, "idx_events_category");
                System.out.println("[1] B+Tree Metapage (idx_events_category on 60,000 rows): " + meta + "\n");

                printExplain(BtreeInternalsLab.explainAnalyze(
                        conn, "[2a] Primary Key lookup (1 row / 60k) -> Index Scan",
                        "SELECT id, category, payload FROM events_btree WHERE id = 42"));

                printExplain(BtreeInternalsLab.explainAnalyze(
                        conn, "[2b] Moderate selectivity (20% rows) -> Bitmap Heap Scan (sorted physical pages)",
                        "SELECT id, payload FROM events_btree WHERE category = 1"));

                printExplain(BtreeInternalsLab.explainAnalyze(
                        conn, "[2c] Low selectivity (60% rows) -> Seq Scan (Planner ignores index!)",
                        "SELECT id, payload FROM events_btree WHERE category IN (1, 2, 3)"));

                printExplain(BtreeInternalsLab.explainAnalyze(
                        conn, "[3a] Index-Only Scan BEFORE VACUUM (" + BtreeInternalsLab.readVisibilityStats(conn) + ")",
                        "SELECT COUNT(*) FROM events_btree WHERE id <= 500"));
            }

            try (Connection conn2 = pg.getPostgresDatabase().getConnection()) {
                BtreeInternalsLab.runVacuum(conn2);
                printExplain(BtreeInternalsLab.explainAnalyze(
                        conn2, "[3b] Index-Only Scan AFTER VACUUM (" + BtreeInternalsLab.readVisibilityStats(conn2) + ")",
                        "SELECT COUNT(*) FROM events_btree WHERE id <= 500"));
            }
        }
    }

    private static void printExplain(BtreeInternalsLab.ExplainObservation obs) {
        System.out.println(obs.label() + ":");
        obs.planLines().stream().limit(6).forEach(line -> System.out.println("  " + line));
        System.out.println();
    }
}
