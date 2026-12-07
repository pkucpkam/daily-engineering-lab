package lab.incident.pool;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PoolExhaustionIncidentTest {

    static EmbeddedPostgres pg;
    static CheckoutApp.FakePaymentGateway gw;
    static CheckoutApp app;

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
        gw = new CheckoutApp.FakePaymentGateway(40);
        app = new CheckoutApp(pg, gw.uri(), 10, 1000);
    }

    @AfterAll
    static void stop() throws Exception {
        app.close();
        gw.close();
        pg.close();
    }

    @Test
    void healthyGatewayHealthyPool() throws Exception {
        gw.latencyMs = 40;
        var r = app.load(pg, "buggy", 40, 60, 200, 4, null);
        assertThat(r.checkoutPoolTimeouts()).isZero();
        assertThat(r.readPoolTimeouts()).isZero();
    }

    @Test
    void slowGatewayExhaustsPoolAndTakesDownUnrelatedReads() throws Exception {
        gw.latencyMs = 600;
        var r = app.load(pg, "buggy", 600, 60, 200, 4, null);
        assertThat(r.peakActive()).isEqualTo(10);
        assertThat(r.peakIdleInTx()).isGreaterThanOrEqualTo(8);          // DB: phiên ngồi chờ HTTP
        assertThat(r.readPoolTimeouts()).isGreaterThan(r.readOk());       // GET /orders chết theo
    }

    @Test
    void shortTransactionsSurviveSlowGateway() throws Exception {
        gw.latencyMs = 600;
        var r = app.load(pg, "fixed", 600, 60, 200, 4, null);
        assertThat(r.checkoutPoolTimeouts()).isZero();
        assertThat(r.readPoolTimeouts()).isZero();
        assertThat(r.readP99()).isLessThan(100);
        assertThat(r.peakIdleInTx()).isZero();
    }
}
