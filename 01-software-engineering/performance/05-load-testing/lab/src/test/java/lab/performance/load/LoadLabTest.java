package lab.performance.load;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class LoadLabTest {

    @Test
    void openModelBelowAndAboveTheKnee() throws Exception {
        try (SampleApi api = SampleApi.startDefault(0)) {
            LoadGenerator gen = new LoadGenerator(URI.create("http://127.0.0.1:" + api.port() + "/api/quote"), api);
            gen.open(50, Duration.ofSeconds(1));                              // warmup

            LoadGenerator.StepResult below = gen.open(100, Duration.ofSeconds(3));
            Thread.sleep(1_000);
            LoadGenerator.StepResult above = gen.open(300, Duration.ofSeconds(3));

            // dưới điểm gãy: đạt đủ tải, latency ≈ thời gian phục vụ (~20ms)
            assertThat(below.achievedRate()).isBetween(85.0, 110.0);
            assertThat(below.p99Ms()).isLessThan(80);
            // trên điểm gãy: throughput bị chặn ở ~200 req/s, latency tăng theo thời gian (hàng đợi lớn dần)
            assertThat(above.achievedRate()).isLessThan(225.0);
            assertThat(above.p99Ms()).isGreaterThan(below.p99Ms() * 5);
            assertThat(above.serverPoolWaitingPeak()).isGreaterThan(20);
        }
    }

    @Test
    void closedModelSelfLimits() throws Exception {
        try (SampleApi api = SampleApi.startDefault(0)) {
            LoadGenerator gen = new LoadGenerator(URI.create("http://127.0.0.1:" + api.port() + "/api/quote"), api);
            LoadGenerator.StepResult r = gen.closed(16, Duration.ofSeconds(3));
            // 16 VU không bao giờ tạo quá 16 request đồng thời → không lỗi, hàng đợi ≤ 12
            assertThat(r.errors()).isZero();
            assertThat(r.serverPoolWaitingPeak()).isLessThanOrEqualTo(12);
            // Little: latency ≈ N / throughput = 16 / ~200 ≈ 80ms
            assertThat(r.p50Ms()).isBetween(50.0, 120.0);
        }
    }
}
