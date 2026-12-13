package lab.performance.latency;

import org.HdrHistogram.Histogram;

import java.util.SplittableRandom;

/**
 * Fan-out: một request gọi song song {@code n} backend và chờ TẤT CẢ trả lời → latency = max của n.
 * Mỗi backend: 99% request 10–100ms, 1% request 100–500ms → p99 của một backend ≈ 100ms.
 */
public final class FanOut {

    static long backendLatencyUs(SplittableRandom r) {
        if (r.nextInt(1000) < 990) {
            return 10_000 + r.nextLong(90_000);
        }
        return 100_000 + r.nextLong(400_000);
    }

    /** Trả về [0] = histogram một backend, [1] = histogram request fan-out tới n backend. */
    public static Histogram[] simulate(int n, int requests, long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        Histogram single = LoadGenerators.newHistogram();
        Histogram fan = LoadGenerators.newHistogram();
        for (int i = 0; i < requests; i++) {
            long max = 0;
            for (int k = 0; k < n; k++) {
                long v = backendLatencyUs(r);
                single.recordValue(v);
                max = Math.max(max, v);
            }
            fan.recordValue(max);
        }
        return new Histogram[]{single, fan};
    }

    /** Xác suất ít nhất một trong n lời gọi chậm hơn percentile p (p tính theo 0..1) của từng backend. */
    public static double probAtLeastOneSlow(int n, double p) {
        return 1 - Math.pow(p, n);
    }

    private FanOut() {
    }
}
