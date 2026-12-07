package lab.database.advisory;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import javax.sql.DataSource;
import java.sql.Connection;

/** Chạy toàn bộ thí nghiệm DB-13 (output ASCII). */
public final class AdvisoryLocksLabRunner {

    private AdvisoryLocksLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== DB-13: Advisory locks & lock contention ===");
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();
            try (Connection c = ds.getConnection()) {
                System.out.println("PostgreSQL " + c.getMetaData().getDatabaseProductVersion());
            }
            System.out.println("[1] Session vs xact scope     : " + AdvisoryLocksLab.sessionVsXact(ds));
            System.out.println("[2] Singleton job on 8 nodes  : ran=" + AdvisoryLocksLab.singletonJob(ds, 8));
            System.out.println("[3] Session lock leak in pool : " + AdvisoryLocksLab.sessionLockLeak(ds));
            System.out.println("[4] Advisory lock capacity    : " + AdvisoryLocksLab.advisoryCapacity(ds, 50_000));

            var bad = AdvisoryLocksLab.ddlPileUp(ds, 50, 0);
            System.out.println("[5a] ALTER without lock_timeout behind idle tx, 50 readers:");
            System.out.println("     readersBlocked=" + bad.readersBlocked() + " readerAvgWaitMs=" + bad.readerAvgWaitMs()
                    + " ddl=" + bad.ddlState());
            bad.tree().forEach(r -> System.out.println("     tree: " + r));

            var good = AdvisoryLocksLab.ddlPileUp(ds, 50, 200);
            System.out.println("[5b] ALTER with lock_timeout=200ms, 50 readers:");
            System.out.println("     readersBlocked=" + good.readersBlocked() + " readerAvgWaitMs=" + good.readerAvgWaitMs()
                    + " ddl=" + good.ddlState());
            good.tree().forEach(r -> System.out.println("     tree: " + r));
        }
    }
}
