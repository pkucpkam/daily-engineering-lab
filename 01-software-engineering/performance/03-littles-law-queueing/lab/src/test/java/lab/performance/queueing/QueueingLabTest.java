package lab.performance.queueing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class QueueingLabTest {

    @Test
    void littlesLawHoldsForMeasuredTimeAverage() {
        MM1Simulator.Result r = MM1Simulator.simulate(0.8, 10, 1_000_000, 1);
        // L đo bằng tích phân số request trong hệ — không dùng công thức — vẫn khớp λ·W
        assertThat(r.timeAvgInSystem()).isCloseTo(r.littleL(), within(r.littleL() * 0.02));
    }

    @Test
    void latencyGrowsNonLinearlyWithUtilization() {
        MM1Simulator.Result at70 = MM1Simulator.simulate(0.7, 10, 1_000_000, 2);
        MM1Simulator.Result at90 = MM1Simulator.simulate(0.9, 10, 1_000_000, 3);
        // lý thuyết: W(0.9)/W(0.7) = (1/0.1)/(1/0.3) = 3, dù tải chỉ tăng 29%
        assertThat(at90.meanResponseTime() / at70.meanResponseTime()).isBetween(2.6, 3.4);
        assertThat(at90.meanResponseTime()).isCloseTo(at90.theoryMeanResponse(), within(at90.theoryMeanResponse() * 0.1));
    }

    @Test
    void moreThreadsOnlyMovesTheQueueToThePool() {
        HiddenQueues.Result base = HiddenQueues.simulate(10_000, 200, 20, 2, 10);
        HiddenQueues.Result moreThreads = HiddenQueues.simulate(10_000, 1000, 20, 2, 10);
        HiddenQueues.Result moreConns = HiddenQueues.simulate(10_000, 200, 40, 2, 10);

        // throughput bị chặn bởi DB pool: 20 conn / 10ms = 2.000 req/s → 10.000 request mất ~5 giây
        assertThat(base.throughputPerSec()).isBetween(1_900.0, 2_050.0);
        // phần lớn thời gian chờ nằm ở accept queue (chờ thread), KHÔNG hiện trên metric pool
        assertThat(base.avgWaitThreadMs()).isGreaterThan(base.avgWaitConnMs() * 5);
        // gấp 5 thread: xong hết vẫn ~5s, chờ chỉ chuyển từ accept queue sang pool pending
        assertThat(moreThreads.makespanMs()).isCloseTo(base.makespanMs(), within(base.makespanMs() * 0.05));
        assertThat(moreThreads.peakWaitingForConn()).isGreaterThan(base.peakWaitingForConn() * 4);
        // gấp đôi connection (nếu DB chịu được): throughput gấp đôi
        assertThat(moreConns.makespanMs()).isLessThan(base.makespanMs() * 0.55);
    }
}
