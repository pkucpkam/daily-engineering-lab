package lab.performance.measure.solutions;

import lab.performance.measure.MeasureFirstRunner;
import lab.performance.measure.OrderQuoteEndpoint;
import lab.performance.measure.StageTimer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** E7: sau khi sửa cache, giai đoạn thống trị đổi sang `price` — vòng lặp điều tra bắt đầu lại. */
class PriceDominatesSolutionTest {

    @Test
    void afterCacheFixPriceBecomesTheBottleneck() {
        OrderQuoteEndpoint ep = new OrderQuoteEndpoint(MeasureFirstRunner.FIXED_TTL_MS, MeasureFirstRunner.DOWNSTREAM_MS, false);
        // Làm nóng cache cho MỌI khách một cách tất định. Warmup ngẫu nhiên của runner phủ đủ 200 khách
        // với xác suất ~99%, nhưng chỉ cần sót 1 khách là pha đo có 1 lần miss 40ms — đủ để lấn át
        // tổng thời gian `price` của vài trăm request và làm test chập chờn.
        StageTimer ignored = new StageTimer();
        for (int i = 0; i < MeasureFirstRunner.CUSTOMERS; i++) {
            ep.handle("C" + i, "SKU-1", ignored);
        }

        StageTimer t = MeasureFirstRunner.run(ep, 8_000);

        assertThat(t.downstreamCalls()).isZero();
        assertThat(t.stageShare().get("price")).isGreaterThan(80.0);
        assertThat(t.histogram().getValueAtPercentile(99)).isLessThan(2_000); // µs
    }
}
