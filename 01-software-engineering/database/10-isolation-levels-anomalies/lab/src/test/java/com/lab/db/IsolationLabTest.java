package com.lab.db;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

class IsolationLabTest {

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
    void provesPostgreSqlIsolationGuaranteesAndLostUpdateDifferences() throws Exception {
        DataSource ds = pg.getPostgresDatabase();

        // Dirty read never happens even if READ_UNCOMMITTED is requested
        assertThat(IsolationAnomaliesLab.testDirtyReadEvenUnderReadUncommitted(ds)).isEqualTo(1000);

        // READ COMMITTED suffers both Non-Repeatable Read (1000->2000) and Phantom Read (3->4)
        var rc = IsolationAnomaliesLab.testNonRepeatableAndPhantom(ds, Connection.TRANSACTION_READ_COMMITTED);
        assertThat(rc.firstRead()).isEqualTo(1000);
        assertThat(rc.secondRead()).isEqualTo(2000);
        assertThat(rc.firstCount()).isEqualTo(3);
        assertThat(rc.secondCount()).isEqualTo(4);

        // PostgreSQL REPEATABLE READ uses Snapshot Isolation -> blocks BOTH Non-Repeatable & Phantom Reads!
        var rr = IsolationAnomaliesLab.testNonRepeatableAndPhantom(ds, Connection.TRANSACTION_REPEATABLE_READ);
        assertThat(rr.firstRead()).isEqualTo(1000);
        assertThat(rr.secondRead()).isEqualTo(1000);
        assertThat(rr.firstCount()).isEqualTo(3);
        assertThat(rr.secondCount()).isEqualTo(3);

        // App-level Read-Modify-Write under READ COMMITTED loses Tx1's +100!
        var lostRc = IsolationAnomaliesLab.testReadModifyWrite(ds, Connection.TRANSACTION_READ_COMMITTED, false);
        assertThat(lostRc.tx2SqlState()).isEqualTo("OK");
        assertThat(lostRc.finalAmount()).isEqualTo(1200);

        // REPEATABLE READ catches concurrent update with serialization failure SQLSTATE 40001
        var rrRejected = IsolationAnomaliesLab.testReadModifyWrite(ds, Connection.TRANSACTION_REPEATABLE_READ, false);
        assertThat(rrRejected.tx2SqlState()).isEqualTo("40001");
        assertThat(rrRejected.finalAmount()).isEqualTo(1100);

        // FOR UPDATE or single atomic UPDATE under READ COMMITTED yields lossless 1300
        var forUpdate = IsolationAnomaliesLab.testReadModifyWrite(ds, Connection.TRANSACTION_READ_COMMITTED, true);
        assertThat(forUpdate.finalAmount()).isEqualTo(1300);

        assertThat(IsolationAnomaliesLab.testAtomicSqlUpdateUnderReadCommitted(ds)).isEqualTo(1300);
    }
}
