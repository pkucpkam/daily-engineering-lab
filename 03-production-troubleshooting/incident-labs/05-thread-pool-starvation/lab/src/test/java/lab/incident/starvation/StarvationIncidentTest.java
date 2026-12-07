package lab.incident.starvation;

import org.junit.jupiter.api.Test;

import java.util.concurrent.ForkJoinPool;

import static org.assertj.core.api.Assertions.assertThat;

class StarvationIncidentTest {

    @Test
    void lowConcurrencyLooksHealthy() throws Exception {
        try (QuoteApp app = new QuoteApp("buggy", 8)) {
            assertThat(app.burst(8, 2, null).timeouts()).isZero();
        }
    }

    @Test
    void concurrencyEqualToPoolSizeStarvesEveryRequest() throws Exception {
        try (QuoteApp app = new QuoteApp("buggy", 8)) {
            var r = app.burst(8, 8, null);
            assertThat(r.ok()).isZero();
            assertThat(r.timeouts()).isEqualTo(8);
        }
    }

    @Test
    void separateIoPoolNeverStarves() throws Exception {
        try (QuoteApp app = new QuoteApp("fixed", 8)) {
            var r = app.burst(8, 16, null);
            assertThat(r.timeouts()).isZero();
            assertThat(r.p99()).isLessThan(1000);
        }
    }

    @Test
    void blockingCallsInDefaultSupplyAsyncSlowDownParallelStreams() throws Exception {
        for (int i = 0; i < 5; i++) {
            QuoteApp.loyaltyScoring();
        }
        int n = ForkJoinPool.getCommonPoolParallelism();
        var blocked = QuoteApp.commonPool("blocked", n, false);
        var isolated = QuoteApp.commonPool("isolated", n, true);
        assertThat(blocked.parallelStreamMs()).isGreaterThan(isolated.parallelStreamMs() * 2);
    }
}
