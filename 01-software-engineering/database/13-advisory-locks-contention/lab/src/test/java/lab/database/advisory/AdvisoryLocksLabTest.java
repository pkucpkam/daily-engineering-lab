package lab.database.advisory;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

class AdvisoryLocksLabTest {

    static EmbeddedPostgres pg;
    static DataSource ds;

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
        ds = pg.getPostgresDatabase();
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    @Test
    void sessionLockSurvivesRollbackXactLockDoesNot() throws Exception {
        var o = AdvisoryLocksLab.sessionVsXact(ds);
        assertThat(o.sessionHeldAfterRollback()).isTrue();
        assertThat(o.xactHeldAfterCommit()).isFalse();
        assertThat(o.heldAfterOneUnlockOfTwo()).isTrue();
        assertThat(o.advisoryRowsInPgLocks()).isEqualTo(1);
    }

    @Test
    void onlyOneNodeRunsSingletonJob() throws Exception {
        assertThat(AdvisoryLocksLab.singletonJob(ds, 8)).isEqualTo(1);
    }

    @Test
    void leakedSessionLockBlocksOthersUntilDiscard() throws Exception {
        var o = AdvisoryLocksLab.sessionLockLeak(ds);
        assertThat(o.otherConnectionCanLock()).isFalse();
        assertThat(o.sameConnectionCanLock()).isTrue();
        assertThat(o.otherCanLockAfterDiscardAll()).isTrue();
    }

    @Test
    void advisoryLocksAreBoundedBySharedLockTable() throws Exception {
        var o = AdvisoryLocksLab.advisoryCapacity(ds, 50_000);
        assertThat(o.sqlState()).isEqualTo("53200"); // out_of_shared_memory
        assertThat(o.acquiredBeforeError()).isLessThan(50_000);
    }

    @Test
    void ddlBehindIdleTransactionBlocksAllReaders() throws Exception {
        var o = AdvisoryLocksLab.ddlPileUp(ds, 20, 0);
        assertThat(o.readersBlocked()).isEqualTo(20);
        assertThat(o.tree()).hasSize(1);
        assertThat(o.tree().get(0).get("root")).isEqualTo("T0(idle tx)");
        assertThat(o.tree().get(0).get("blocked_total")).isEqualTo(21); // ALTER + 20 reader
        assertThat(o.ddlState()).isEqualTo("OK");
    }

    @Test
    void lockTimeoutOnDdlProtectsReaders() throws Exception {
        var o = AdvisoryLocksLab.ddlPileUp(ds, 20, 200);
        assertThat(o.ddlState()).isEqualTo("55P03");
        assertThat(o.readersBlocked()).isZero();
        assertThat(o.tree()).isEmpty();
    }
}
