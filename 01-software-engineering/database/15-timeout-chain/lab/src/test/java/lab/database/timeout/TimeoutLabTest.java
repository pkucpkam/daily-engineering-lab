package lab.database.timeout;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TimeoutLabTest {

    static EmbeddedPostgres pg;

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    @Test
    void eachTimeoutKindFailsDifferently() throws Exception {
        Map<String, TimeoutLab.Outcome> o = TimeoutLab.timeoutKinds(pg);
        // server-side: query bị hủy, không để lại gì
        assertThat(o.get("statement_timeout=300ms").sqlState()).isEqualTo("57014");
        assertThat(o.get("statement_timeout=300ms").elapsedMs()).isLessThan(1000);
        assertThat(o.get("lock_timeout=300ms").sqlState()).isEqualTo("55P03");
        // idle in transaction: server đóng hẳn phiên → client chỉ thấy lỗi I/O ở câu kế tiếp
        assertThat(o.get("idle_in_tx_timeout=300ms").sqlState()).startsWith("08");
        // client cancel thật sự (CancelRequest) → server hủy query
        assertThat(o.get("jdbc setQueryTimeout=1s").sqlState()).isEqualTo("57014");
        assertThat(o.get("jdbc setQueryTimeout=1s").ghostsAfterError()).isZero();
        // socketTimeout: client bỏ đi, query vẫn chạy trên DB
        assertThat(o.get("pgjdbc socketTimeout=1s").sqlState()).isEqualTo("08006");
        assertThat(o.get("pgjdbc socketTimeout=1s").ghostsAfterError()).isGreaterThanOrEqualTo(1);
        assertThat(o.get("pgjdbc loginTimeout=1s").sqlState()).isEqualTo("08001");
    }

    @Test
    void wrongChainLeavesGhostQueriesAndWastesDbTime() throws Exception {
        TimeoutLab.ChainResult r = TimeoutLab.chain(pg, TimeoutLabRunner.WRONG);
        assertThat(r.clientGaveUp()).isEqualTo(20);
        assertThat(r.ghostsAfterClientDeadline()).isEqualTo(5);      // cả pool đang chạy cho "không ai"
        assertThat(r.dbCompletedForNobody()).isEqualTo(20);
        assertThat(r.drainMs()).isGreaterThan(10_000);               // 4 đợt × 3s
    }

    @Test
    void rightChainFailsFastWithoutGhostsAndKeepsHealthyTraffic() throws Exception {
        TimeoutLab.ChainResult bad = TimeoutLab.chain(pg, TimeoutLabRunner.RIGHT);
        assertThat(bad.clientGaveUp()).isZero();                     // client luôn nhận được câu trả lời (lỗi) trước deadline
        assertThat(bad.ghostsAfterClientDeadline()).isZero();
        assertThat(bad.statementCancels() + bad.poolTimeouts()).isEqualTo(20);
        assertThat(bad.drainMs()).isLessThan(1000);

        TimeoutLab.ChainResult ok = TimeoutLab.chain(pg, TimeoutLabRunner.RIGHT_HEALTHY);
        assertThat(ok.clientOk()).isEqualTo(20);
    }
}
