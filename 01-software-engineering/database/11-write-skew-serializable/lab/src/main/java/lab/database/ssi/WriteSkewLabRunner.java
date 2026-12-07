package lab.database.ssi;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import javax.sql.DataSource;
import java.sql.Connection;

/** Chạy toàn bộ thí nghiệm DB-11 và in kết quả. */
public final class WriteSkewLabRunner {

    private WriteSkewLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-11: Write skew & SERIALIZABLE (SSI) ===");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();
            try (Connection c = ds.getConnection()) {
                System.out.println("PostgreSQL " + c.getMetaData().getDatabaseProductVersion());
            }

            WriteSkewLab.setup(ds, 1, false);
            System.out.println("[1] REPEATABLE READ, same shift    : "
                    + WriteSkewLab.twoDoctors(ds, Connection.TRANSACTION_REPEATABLE_READ, 1, 1)
                    + "  <-- write skew: nobody on call!");

            WriteSkewLab.setup(ds, 1, false);
            System.out.println("[2] SERIALIZABLE, same shift       : "
                    + WriteSkewLab.twoDoctors(ds, Connection.TRANSACTION_SERIALIZABLE, 1, 1));
            System.out.println("    error: " + WriteSkewLab.Step.lastError.replace("\n", " | "));

            WriteSkewLab.setup(ds, 1, false);
            System.out.println("[3] READ COMMITTED + FOR UPDATE    : " + WriteSkewLab.twoDoctorsForUpdate(ds, 1));

            WriteSkewLab.setup(ds, 1, false);
            System.out.println("[4] SERIALIZABLE + retry (2 threads): " + WriteSkewLab.concurrentWithRetry(ds, 1));

            int shifts = 2000;
            WriteSkewLab.setup(ds, shifts, false);
            System.out.println("[5a] Plan NO index    : " + WriteSkewLab.plan(ds, 1));
            System.out.println("     SIRead locks     : " + WriteSkewLab.siReadLocksAfterRead(ds, 1));
            System.out.println("     2 DIFFERENT shifts (1 vs " + shifts + ") : "
                    + WriteSkewLab.twoDoctors(ds, Connection.TRANSACTION_SERIALIZABLE, 1, shifts)
                    + "  <-- false positive?");

            WriteSkewLab.setup(ds, shifts, true);
            System.out.println("[5b] Plan WITH index  : " + WriteSkewLab.plan(ds, 1));
            System.out.println("     SIRead locks     : " + WriteSkewLab.siReadLocksAfterRead(ds, 1));
            System.out.println("     2 DIFFERENT shifts (1 vs " + shifts + ") : "
                    + WriteSkewLab.twoDoctors(ds, Connection.TRANSACTION_SERIALIZABLE, 1, shifts));

            System.out.println("[6] Workload 8 threads x 1000 ops - cost & correctness:");
            for (int hotShifts : new int[]{4, 200}) {
                for (WriteSkewLab.Mode m : WriteSkewLab.Mode.values()) {
                    System.out.println("    " + WriteSkewLab.workload(ds, m, 8, hotShifts, 1000));
                }
            }
        }
    }
}
