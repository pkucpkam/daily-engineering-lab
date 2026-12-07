package lab.database.rowlocks;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.Map;

/** Chạy toàn bộ thí nghiệm DB-12 và in kết quả (ASCII để console Windows hiển thị đúng). */
public final class RowLocksLabRunner {

    private RowLocksLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-12: Row locks, FOR UPDATE, SKIP LOCKED ===");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();
            try (Connection c = ds.getConnection()) {
                System.out.println("PostgreSQL " + c.getMetaData().getDatabaseProductVersion());
            }

            System.out.println("[1] Conflict matrix (row = held by T1, col = requested by T2 NOWAIT; ok / XX):");
            Map<String, Map<String, Boolean>> m = RowLocksLab.conflictMatrix(ds);
            System.out.printf("    %-18s", "");
            for (String req : RowLocksLab.MODES) {
                System.out.printf("%-19s", req);
            }
            System.out.println();
            for (var e : m.entrySet()) {
                System.out.printf("    %-18s", e.getKey());
                for (boolean ok : e.getValue().values()) {
                    System.out.printf("%-19s", ok ? "ok" : "XX");
                }
                System.out.println();
            }

            System.out.println("[2] FK check vs UPDATE on parent: " + RowLocksLab.updateVsForeignKey(ds));
            System.out.println("[3] Where row locks live         : " + RowLocksLab.whereRowLocksLive(ds, 10_000));
            System.out.println("[4] Lock queue on 1 row          :");
            for (var w : RowLocksLab.lockQueue(ds)) {
                System.out.println("    " + w);
            }
            System.out.println("[5] Wait policies                : ");
            for (var w : RowLocksLab.waitPolicies(ds)) {
                System.out.println("    " + w);
            }
            System.out.println("[6] FOR UPDATE + JOIN            : " + RowLocksLab.joinLocking(ds));

            System.out.println("[7] Job queue, 600 jobs x 5ms work (lock held while working):");
            for (RowLocksLab.ClaimMode mode : RowLocksLab.ClaimMode.values()) {
                for (int workers : new int[]{1, 2, 4, 8}) {
                    System.out.println("    " + RowLocksLab.runQueue(ds, mode, workers, 600, 5));
                }
            }
        }
    }
}
