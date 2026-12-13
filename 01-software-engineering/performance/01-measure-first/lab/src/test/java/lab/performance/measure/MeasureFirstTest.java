package lab.performance.measure;

import org.HdrHistogram.Histogram;
import org.junit.jupiter.api.Test;

import static lab.performance.measure.MeasureFirstRunner.BUGGY_TTL_MS;
import static lab.performance.measure.MeasureFirstRunner.DOWNSTREAM_MS;
import static lab.performance.measure.MeasureFirstRunner.FIXED_TTL_MS;
import static org.assertj.core.api.Assertions.assertThat;

class MeasureFirstTest {

    @Test
    void averageHidesTheTail() {
        Histogram h = MeasureFirstRunner.run(new OrderQuoteEndpoint(BUGGY_TTL_MS, DOWNSTREAM_MS, false), 4_000).histogram();
        // trung bình nằm giữa "khoảng trống": không request nào thật sự mất khoảng thời gian đó
        assertThat(h.getValueAtPercentile(50)).isLessThan((long) h.getMean());
        assertThat(h.getValueAtPercentile(99)).isGreaterThan((long) (h.getMean() * 4));
    }

    @Test
    void optimizingTheSuspectBarelyHelpsWhileFixingTheMeasuredBottleneckDoes() {
        StageTimer base = MeasureFirstRunner.run(new OrderQuoteEndpoint(BUGGY_TTL_MS, DOWNSTREAM_MS, false), 4_000);
        assertThat(base.stageShare().get("loadCustomer")).isGreaterThan(50.0);
        assertThat(base.stageShare().get("render")).isLessThan(10.0);

        StageTimer render = MeasureFirstRunner.run(new OrderQuoteEndpoint(BUGGY_TTL_MS, DOWNSTREAM_MS, true), 4_000);
        StageTimer cache = MeasureFirstRunner.run(new OrderQuoteEndpoint(FIXED_TTL_MS, DOWNSTREAM_MS, false), 4_000);
        double baseMean = base.histogram().getMean();
        assertThat(render.histogram().getMean()).isGreaterThan(baseMean * 0.8);
        assertThat(cache.histogram().getMean()).isLessThan(baseMean * 0.5);
        assertThat(cache.downstreamCalls()).isZero();
    }
}
