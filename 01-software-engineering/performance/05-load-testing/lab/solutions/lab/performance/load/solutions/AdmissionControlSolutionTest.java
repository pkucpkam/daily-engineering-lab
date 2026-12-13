package lab.performance.load.solutions;

import lab.performance.load.LoadGenerator;
import lab.performance.load.SampleApi;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * E8: quá tải 260 req/s (điểm gãy ~200). So hàng đợi vô hạn với admission control.
 * Little: muốn chờ tối đa ~200ms ở throughput 200 req/s → tối đa 200 × 0,2 = 40 request chờ + 4 đang dùng DB = 44.
 */
class AdmissionControlSolutionTest {

    static LoadGenerator.StepResult overload(SampleApi api) throws Exception {
        LoadGenerator gen = new LoadGenerator(URI.create("http://127.0.0.1:" + api.port() + "/api/quote"), api);
        gen.open(50, Duration.ofSeconds(1));                       // warmup
        return gen.open(260, Duration.ofSeconds(5));
    }

    @Test
    void rejectingEarlyKeepsLatencyOfSuccessfulRequestsBounded() throws Exception {
        LoadGenerator.StepResult unbounded;
        try (SampleApi api = SampleApi.startDefault(0)) {
            unbounded = overload(api);
        }
        LoadGenerator.StepResult bounded;
        try (SampleApi api = new SampleApi(0, 4, 20, 1_000, 64).withMaxInflight(44)) {
            api.start();
            bounded = overload(api);
        }
        System.out.printf("260 req/s — không giới hạn: đạt %.0f req/s, lỗi %d, p99 thành công %.0fms%n",
                unbounded.achievedRate(), unbounded.errors(), unbounded.p99SuccessMs());
        System.out.printf("260 req/s — maxInflight 44: đạt %.0f req/s, lỗi %d, p99 thành công %.0fms%n",
                bounded.achievedRate(), bounded.errors(), bounded.p99SuccessMs());

        // throughput tốt ngang (hoặc hơn): năng lực DB không đổi
        assertThat(bounded.achievedRate()).isGreaterThan(unbounded.achievedRate() * 0.9);
        // người được phục vụ chờ ngắn hơn hẳn: hàng đợi có trần
        assertThat(bounded.p99SuccessMs()).isLessThan(400);
        assertThat(unbounded.p99SuccessMs()).isGreaterThan(bounded.p99SuccessMs() * 2);
    }
}
