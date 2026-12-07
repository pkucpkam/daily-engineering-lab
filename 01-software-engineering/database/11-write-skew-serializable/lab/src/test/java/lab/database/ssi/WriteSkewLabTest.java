package lab.database.ssi;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

class WriteSkewLabTest {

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
    void repeatableReadAllowsWriteSkew() throws Exception {
        WriteSkewLab.setup(ds, 1, false);
        var o = WriteSkewLab.twoDoctors(ds, Connection.TRANSACTION_REPEATABLE_READ, 1, 1);
        assertThat(o.tx1State()).isEqualTo("OK");
        assertThat(o.tx2State()).isEqualTo("OK");
        assertThat(o.onDutyLeft()).isZero(); // invariant bị phá mà không ai báo lỗi
    }

    @Test
    void serializableAbortsOneTransaction() throws Exception {
        WriteSkewLab.setup(ds, 1, false);
        var o = WriteSkewLab.twoDoctors(ds, Connection.TRANSACTION_SERIALIZABLE, 1, 1);
        assertThat(o.onDutyLeft()).isEqualTo(1);
        assertThat(java.util.List.of(o.tx1State(), o.tx2State())).containsExactlyInAnyOrder("OK", "40001");
    }

    @Test
    void forUpdateOnAllRowsOfShiftPreventsWriteSkew() throws Exception {
        WriteSkewLab.setup(ds, 1, false);
        var o = WriteSkewLab.twoDoctorsForUpdate(ds, 1);
        assertThat(o.onDutyLeft()).isEqualTo(1);
        assertThat(o.tx2State()).startsWith("REFUSED");
    }

    @Test
    void retryLoopKeepsInvariant() throws Exception {
        WriteSkewLab.setup(ds, 1, false);
        var o = WriteSkewLab.concurrentWithRetry(ds, 1);
        assertThat(o.onDutyLeft()).isEqualTo(1);
        assertThat(o.wentOff()).isEqualTo(1);
        assertThat(o.refused()).isEqualTo(1);
    }

    @Test
    void seqScanCausesFalsePositiveIndexDoesNot() throws Exception {
        WriteSkewLab.setup(ds, 2000, false);
        assertThat(WriteSkewLab.siReadLocksAfterRead(ds, 1)).containsKey("relation:on_call");
        var noIndex = WriteSkewLab.twoDoctors(ds, Connection.TRANSACTION_SERIALIZABLE, 1, 2000);
        assertThat(java.util.List.of(noIndex.tx1State(), noIndex.tx2State())).contains("40001");

        WriteSkewLab.setup(ds, 2000, true);
        assertThat(WriteSkewLab.siReadLocksAfterRead(ds, 1)).doesNotContainKey("relation:on_call");
        var withIndex = WriteSkewLab.twoDoctors(ds, Connection.TRANSACTION_SERIALIZABLE, 1, 2000);
        assertThat(withIndex.tx1State()).isEqualTo("OK");
        assertThat(withIndex.tx2State()).isEqualTo("OK");
    }

    @Test
    void safeModesNeverViolateInvariant() throws Exception {
        assertThat(WriteSkewLab.workload(ds, WriteSkewLab.Mode.SERIALIZABLE_RETRY, 4, 4, 100).violations()).isZero();
        assertThat(WriteSkewLab.workload(ds, WriteSkewLab.Mode.READ_COMMITTED_FOR_UPDATE, 4, 4, 100).violations()).isZero();
    }
}
