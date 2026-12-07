package lab.incident.nplus1;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NPlusOneIncidentTest {

    static EmbeddedPostgres pg;
    static OrderListApp app;

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
        app = new OrderListApp(pg);
        app.seed(2_000, 20_000);
    }

    @AfterAll
    static void stop() throws Exception {
        app.close();
        pg.close();
    }

    @Test
    void buggyEndpointIssuesOneQueryPerRow() {
        OrderListApp.NetworkLatency.rttMicros = 0;
        var s = app.measure("buggy", 3, 50);
        assertThat(s.rows()).isEqualTo(50);
        assertThat(s.sqlStatements()).isEqualTo(51);       // 1 + N
    }

    @Test
    void fixedEndpointIssuesOneQueryAndReturnsSameData() {
        OrderListApp.NetworkLatency.rttMicros = 0;
        var s = app.measure("fixed", 3, 50);
        assertThat(s.sqlStatements()).isEqualTo(1);
        assertThat(app.listOrdersFixed(3, 50)).isEqualTo(app.listOrdersBuggy(3, 50));
    }

    @Test
    void latencyGapAppearsOnlyWhenEveryRoundTripCosts() {
        OrderListApp.NetworkLatency.rttMicros = 1_000;     // 1ms RTT như prod (khác AZ)
        var buggy = app.measure("buggy", 20, 50);
        var fixed = app.measure("fixed", 20, 50);
        OrderListApp.NetworkLatency.rttMicros = 0;
        assertThat(buggy.p50Ms()).isGreaterThan(fixed.p50Ms() + 40); // ≥ 50 RTT thêm
    }
}
