package lab.performance.latency;

import org.HdrHistogram.Histogram;
import org.junit.jupiter.api.Test;

import static lab.performance.latency.LatencyLabRunner.DURATION_US;
import static lab.performance.latency.LatencyLabRunner.INTERVAL_US;
import static org.assertj.core.api.Assertions.assertThat;

class LatencyLabTest {

    @Test
    void closedLoopHidesTheStall() {
        Histogram co = LoadGenerators.closedLoop(LatencyLabRunner.service(), INTERVAL_US, DURATION_US);
        // 11 pause trong 2 phút, mỗi pause chỉ "bắt" được 1 request → p99 vẫn 1ms
        assertThat(co.getValueAtPercentile(99)).isLessThanOrEqualTo(1_001);
        assertThat(co.getMaxValue()).isGreaterThan(400_000);
    }

    @Test
    void openLoopSeesWhatUsersSee() {
        Histogram open = LoadGenerators.openLoop(LatencyLabRunner.service(), INTERVAL_US, DURATION_US);
        // ~5% thời gian server đứng hình → ~5% request bị kẹt → p99 hàng trăm ms
        assertThat(open.getValueAtPercentile(99)).isGreaterThan(300_000);
        assertThat(open.getValueAtPercentile(90)).isLessThan(5_000);
    }

    @Test
    void hdrCorrectionApproximatesOpenLoop() {
        Histogram fixed = LoadGenerators.closedLoopCorrected(LatencyLabRunner.service(), INTERVAL_US, DURATION_US);
        Histogram open = LoadGenerators.openLoop(LatencyLabRunner.service(), INTERVAL_US, DURATION_US);
        double ratio = (double) fixed.getValueAtPercentile(99) / open.getValueAtPercentile(99);
        assertThat(ratio).isBetween(0.8, 1.25);
    }

    @Test
    void fanOutOfTenTurnsBackendP999IntoRequestP99() {
        Histogram[] h = FanOut.simulate(10, 50_000, 7);
        Histogram single = h[0];
        Histogram fan = h[1];
        assertThat(single.getValueAtPercentile(99)).isBetween(90_000L, 110_000L);
        // ~9,6% request fan-out dính ít nhất một lời gọi chậm → p90 của fan-out đã chạm vùng chậm
        assertThat(fan.getValueAtPercentile(95)).isGreaterThan(100_000);
        assertThat(FanOut.probAtLeastOneSlow(10, 0.99)).isCloseTo(0.0956, org.assertj.core.data.Offset.offset(0.001));
    }
}
