package lab.incident.starvation;

import org.junit.jupiter.api.Test;

import java.util.concurrent.ForkJoinPool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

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
    void blockingCallsInDefaultSupplyAsyncLeaveParallelStreamsOneThread() throws Exception {
        int n = ForkJoinPool.getCommonPoolParallelism();
        assumeThat(n).as("cần ít nhất 3 CPU để commonPool có từ 2 worker").isGreaterThan(1);
        var blocked = QuoteApp.commonPool("blocked", n, false);
        var isolated = QuoteApp.commonPool("isolated", n, true);
        // Đếm thread thay vì so thời gian: chậm đi mấy lần tùy số nhân của máy, còn cơ chế thì không đổi.
        assertThat(blocked.streamThreads()).isEqualTo(1);
        assertThat(isolated.streamThreads()).isGreaterThan(1);
    }
}
