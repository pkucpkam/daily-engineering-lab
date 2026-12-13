package lab.performance.latency.solutions;

import lab.performance.latency.LoadGenerators;
import org.HdrHistogram.Histogram;
import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * E7: hedged request (Dean & Barroso, The Tail at Scale). Cùng phân phối backend với FanOut:
 * 99% 10–100ms, 1% 100–500ms. Sau H ms chưa xong → gửi bản sao, lấy cái về trước.
 */
class HedgedRequestSolutionTest {

    static long backend(SplittableRandom r) {
        return r.nextInt(1000) < 990 ? 10_000 + r.nextLong(90_000) : 100_000 + r.nextLong(400_000);
    }

    @Test
    void hedgingAtBackendP99CutsFanOutTailWithFewExtraCalls() {
        long hedgeAfterUs = 100_000;   // ≈ p99 của backend
        SplittableRandom r = new SplittableRandom(11);
        Histogram plain = LoadGenerators.newHistogram();
        Histogram hedged = LoadGenerators.newHistogram();
        long calls = 0;
        long extraCalls = 0;

        for (int req = 0; req < 50_000; req++) {
            long maxPlain = 0;
            long maxHedged = 0;
            for (int k = 0; k < 10; k++) {
                long l1 = backend(r);
                calls++;
                long effective = l1;
                if (l1 > hedgeAfterUs) {
                    extraCalls++;
                    effective = Math.min(l1, hedgeAfterUs + backend(r));
                }
                maxPlain = Math.max(maxPlain, l1);
                maxHedged = Math.max(maxHedged, effective);
            }
            plain.recordValue(maxPlain);
            hedged.recordValue(maxHedged);
        }

        double extraPct = 100.0 * extraCalls / calls;
        System.out.printf("fan-out 10: p99 không hedge = %.0fms, có hedge = %.0fms, lời gọi thêm = %.2f%%%n",
                plain.getValueAtPercentile(99) / 1000.0, hedged.getValueAtPercentile(99) / 1000.0, extraPct);
        assertThat(plain.getValueAtPercentile(99)).isGreaterThan(400_000);
        assertThat(hedged.getValueAtPercentile(99)).isLessThan(250_000);
        assertThat(extraPct).isLessThan(3.0);
    }
}
