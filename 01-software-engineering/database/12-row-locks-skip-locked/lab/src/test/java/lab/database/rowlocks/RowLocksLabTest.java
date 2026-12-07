package lab.database.rowlocks;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RowLocksLabTest {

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
    void conflictMatrixMatchesDocs() throws Exception {
        Map<String, Map<String, Boolean>> m = RowLocksLab.conflictMatrix(ds);
        // PG Docs, Table "Conflicting Row-Level Locks"
        assertThat(m.get("FOR KEY SHARE").values()).containsExactly(true, true, true, false);
        assertThat(m.get("FOR SHARE").values()).containsExactly(true, true, false, false);
        assertThat(m.get("FOR NO KEY UPDATE").values()).containsExactly(true, false, false, false);
        assertThat(m.get("FOR UPDATE").values()).containsExactly(false, false, false, false);
    }

    @Test
    void nonKeyUpdateDoesNotBlockChildInsertButKeyUpdateDoes() throws Exception {
        var o = RowLocksLab.updateVsForeignKey(ds);
        assertThat(o.nonKeyUpdateThenChildInsert()).isEqualTo("OK");
        assertThat(o.keyUpdateThenChildInsert()).isEqualTo(RowLocksLab.LOCK_NOT_AVAILABLE);
    }

    @Test
    void rowLocksAreStoredInTupleNotInLockTable() throws Exception {
        var o = RowLocksLab.whereRowLocksLive(ds, 10_000);
        assertThat(o.rowsLocked()).isEqualTo(10_000);
        assertThat(o.pgLocksRowsForPid()).isLessThan(10);
        assertThat(o.xmaxIsLockerXid()).isTrue();
    }

    @Test
    void secondWaiterQueuesBehindFirstWaiter() throws Exception {
        List<RowLocksLab.Waiter> w = RowLocksLab.lockQueue(ds);
        assertThat(w.get(0).who()).isEqualTo("T2");
        assertThat(w.get(0).waitEvent()).isEqualTo("transactionid");
        assertThat(w.get(0).blockedBy()).containsExactly("T1");
        assertThat(w.get(1).who()).isEqualTo("T3");
        assertThat(w.get(1).waitEvent()).isEqualTo("tuple");
        assertThat(w.get(1).blockedBy()).containsExactly("T2");
    }

    @Test
    void waitPolicies() throws Exception {
        var p = RowLocksLab.waitPolicies(ds);
        assertThat(p.get(0).sqlState()).isEqualTo("55P03");
        assertThat(p.get(0).elapsedMs()).isLessThan(150);
        assertThat(p.get(1).sqlState()).isEqualTo("55P03");
        assertThat(p.get(1).elapsedMs()).isBetween(250L, 1500L);
        assertThat(p.get(2).sqlState()).isEqualTo("OK(rows=0)");
    }

    @Test
    void joinLocksBothTablesUnlessForUpdateOf() throws Exception {
        var o = RowLocksLab.joinLocking(ds);
        assertThat(o.plainJoinThenUpdateCustomer()).isEqualTo("55P03");
        assertThat(o.forUpdateOfThenUpdateCustomer()).isEqualTo("OK");
        assertThat(o.leftJoinError()).startsWith("0A000");
    }

    @Test
    void skipLockedQueueProcessesEachJobExactlyOnceAndScales() throws Exception {
        var one = RowLocksLab.runQueue(ds, RowLocksLab.ClaimMode.SKIP_LOCKED, 1, 200, 5);
        var four = RowLocksLab.runQueue(ds, RowLocksLab.ClaimMode.SKIP_LOCKED, 4, 200, 5);
        assertThat(four.duplicates()).isZero();
        assertThat(four.leftover()).isZero();
        assertThat(four.jobsPerSec()).isGreaterThan(one.jobsPerSec() * 2.5);
    }

    @Test
    void plainForUpdateQueueIsCorrectButDoesNotScale() throws Exception {
        var one = RowLocksLab.runQueue(ds, RowLocksLab.ClaimMode.FOR_UPDATE, 1, 200, 5);
        var four = RowLocksLab.runQueue(ds, RowLocksLab.ClaimMode.FOR_UPDATE, 4, 200, 5);
        assertThat(four.duplicates()).isZero();
        assertThat(four.leftover()).isZero();
        assertThat(four.jobsPerSec()).isLessThan(one.jobsPerSec() * 1.5);
    }
}
