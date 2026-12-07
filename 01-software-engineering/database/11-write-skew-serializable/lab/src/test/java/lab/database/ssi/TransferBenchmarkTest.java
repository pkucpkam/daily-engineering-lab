package lab.database.ssi;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;

import static lab.database.ssi.TransferBenchmark.Strategy.*;
import static org.assertj.core.api.Assertions.assertThat;

/** CD-01: chỉ "đọc → tính ở app → ghi" ở READ COMMITTED phá bất biến; mọi chiến lược khác giữ tổng tiền. */
class TransferBenchmarkTest {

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
    void onlyReadCommittedReadModifyWriteBreaksTheInvariant() throws Exception {
        assertThat(TransferBenchmark.run(ds, RC_READ_MODIFY_WRITE, 10, 8, 1500).sumDrift()).isNotZero();
        for (TransferBenchmark.Strategy s : new TransferBenchmark.Strategy[]{
                RC_ATOMIC_UPDATE, RC_FOR_UPDATE_ORDERED, RR_READ_MODIFY_WRITE, SER_READ_MODIFY_WRITE}) {
            TransferBenchmark.Result r = TransferBenchmark.run(ds, s, 10, 8, 1500);
            assertThat(r.sumDrift()).as(s.name()).isZero();
            assertThat(r.negativeAccounts()).as(s.name()).isZero();
        }
    }

    @Test
    void retriesExplodeOnlyUnderHotContention() throws Exception {
        var hot = TransferBenchmark.run(ds, SER_READ_MODIFY_WRITE, 10, 8, 1500);
        var cold = TransferBenchmark.run(ds, SER_READ_MODIFY_WRITE, 10_000, 8, 1500);
        assertThat(hot.retries()).isGreaterThan(hot.committed());       // nóng: retry > commit
        assertThat(cold.retries()).isLessThan(cold.committed() / 20);   // nguội: < 5%
    }
}
