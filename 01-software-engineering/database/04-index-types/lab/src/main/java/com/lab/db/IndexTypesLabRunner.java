package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import java.sql.Connection;

/**
 * Runner measuring B-tree vs BRIN size & speed on 300,000 log rows, plus GIN pg_trgm,
 * GIN tsvector, Partial Index, and Expression Index execution plans.
 */
public final class IndexTypesLabRunner {

    private IndexTypesLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-04: PostgreSQL Index Types (Hash, GIN, GiST, BRIN, Partial, Expression) Lab ===");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start();
             Connection conn = pg.getPostgresDatabase().getConnection()) {

            var brinCmp = IndexTypesLab.compareBtreeVsBrinOnTimeSeries(conn, 300_000);
            System.out.printf("[1] B-tree vs BRIN on %,d monotonic log rows (table=%,d bytes):%n",
                    brinCmp.rowCount(), brinCmp.tableBytes());
            System.out.printf("  B-tree index size: %,10d bytes (%.2f MB) | range exec=%.3f ms%n",
                    brinCmp.btreeBytes(), brinCmp.btreeBytes() / (1024.0 * 1024.0), brinCmp.btreeRangeMs());
            System.out.printf("  BRIN   index size: %,10d bytes (%.1f KB)  | range exec=%.3f ms | size ratio=%.1fx smaller!%n",
                    brinCmp.brinBytes(), brinCmp.brinBytes() / 1024.0, brinCmp.brinRangeMs(),
                    (double) brinCmp.btreeBytes() / brinCmp.brinBytes());
            System.out.println("  BRIN Plan:\n    " + brinCmp.brinPlanHeadline() + "\n");

            System.out.println("[2] GIN (pg_trgm + Full-Text), Expression lower(email) & Partial Index (30,000 rows):");
            for (var chk : IndexTypesLab.demonstrateGinPartialAndExpression(conn)) {
                System.out.printf("  * %s | idxBytes=%,d | exec=%.3f ms%n",
                        chk.label(), chk.indexBytes(), chk.execTimeMs());
                System.out.println("    " + chk.planText() + "\n");
            }
        }
    }
}
