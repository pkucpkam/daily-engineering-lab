package lab.performance.latency.solutions;

import lab.performance.latency.LoadGenerators;
import org.HdrHistogram.Histogram;
import org.junit.jupiter.api.Test;

import java.util.SplittableRandom;

import static org.assertj.core.api.Assertions.assertThat;

/** E6: "trung bình các p99" ≠ p99 của toàn bộ. Phải gộp histogram rồi mới tính percentile. */
class PercentileMergeSolutionTest {

    static Histogram pod(boolean gcHeavy, long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        Histogram h = LoadGenerators.newHistogram();
        for (int i = 0; i < 100_000; i++) {                 // lưu lượng như nhau cho mọi pod
            boolean slow = gcHeavy && r.nextInt(100) < 10;
            h.recordValue(slow ? 800_000 : 5_000 + r.nextLong(15_000));
        }
        return h;
    }

    @Test
    void averagingPercentilesHidesTheBadPod() {
        Histogram[] pods = {pod(false, 1), pod(false, 2), pod(false, 3), pod(true, 4)};

        double avgOfP99 = 0;
        Histogram merged = LoadGenerators.newHistogram();
        for (Histogram p : pods) {
            avgOfP99 += p.getValueAtPercentile(99) / 4.0;
            merged.add(p);
        }
        long mergedP99 = merged.getValueAtPercentile(99);

        System.out.printf("avg(p99 từng pod) = %.1fms, p99 gộp = %.1fms%n", avgOfP99 / 1000, mergedP99 / 1000.0);
        assertThat(avgOfP99).isLessThan(230_000);           // ≈ (3 × 20ms + 800ms) / 4 ≈ 215ms
        assertThat(mergedP99).isGreaterThan((long) (avgOfP99 * 3));   // ≈ 800ms
    }
}
