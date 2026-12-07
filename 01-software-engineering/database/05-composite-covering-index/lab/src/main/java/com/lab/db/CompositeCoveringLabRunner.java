package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.sql.Connection;

/**
 * Runner showing before/after EXPLAIN (ANALYZE, BUFFERS) for Composite + INCLUDE Covering Index
 * and write amplification between 1 vs 6 indexes on 50,000 bulk inserts.
 */
public final class CompositeCoveringLabRunner {

    private CompositeCoveringLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-05: Composite & Covering Index (INCLUDE) Lab ===");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start();
             Connection conn = pg.getPostgresDatabase().getConnection()) {

            CompositeCoveringLab.seedOrdersTable(conn, 80_000);
            System.out.println("[1] Pagination Query Tuning (80,000 rows: WHERE merchant_id=7 AND status='PAID' ORDER BY created_at DESC LIMIT 20):\n");
            for (var p : CompositeCoveringLab.compareBeforeAndAfterCoveringIndex(conn)) {
                System.out.printf("  %s | exec=%.3f ms | sharedHitBlocks=%d%n",
                        p.label(), p.execTimeMs(), p.sharedHitBlocks());
                p.lines().stream().limit(5).forEach(line -> System.out.println("    " + line));
                System.out.println();
            }

            System.out.println("[2] Write Amplification Cost (Inserting 50,000 rows with 1 index vs 6 indexes):");
            for (var w : CompositeCoveringLab.measureWriteCost(conn, 50_000)) {
                System.out.printf("  %-42s | %4d ms | WAL generated=%,10d bytes (%.2f MB)%n",
                        w.label(), w.elapsedMs(), w.walBytesGenerated(), w.walBytesGenerated() / (1024.0 * 1024.0));
            }
        }
    }
}
