package lab.performance.measure;

import org.HdrHistogram.Histogram;

import java.util.LinkedHashMap;
import java.util.Map;

/** Gom thời gian theo giai đoạn (tổng) và phân phối latency toàn request (HdrHistogram, µs). */
public final class StageTimer {
    private final Map<String, long[]> stageNanos = new LinkedHashMap<>();
    private final Histogram total = new Histogram(60_000_000L, 3);

    public synchronized void record(String stage, long nanos) {
        stageNanos.computeIfAbsent(stage, k -> new long[1])[0] += nanos;
    }

    public synchronized void recordTotal(long nanos) {
        total.recordValue(Math.max(1, nanos / 1_000));
    }

    public synchronized Map<String, Double> stageShare() {
        long sum = stageNanos.values().stream().mapToLong(v -> v[0]).sum();
        Map<String, Double> out = new LinkedHashMap<>();
        stageNanos.forEach((k, v) -> out.put(k, 100.0 * v[0] / sum));
        return out;
    }

    public synchronized long stageNanos(String stage) {
        return stageNanos.getOrDefault(stage, new long[1])[0];
    }

    public synchronized Histogram histogram() {
        return total.copy();
    }

    private long downstreamCalls;

    public synchronized void setDownstreamCalls(long n) {
        downstreamCalls = n;
    }

    public synchronized long downstreamCalls() {
        return downstreamCalls;
    }

    public synchronized String summary() {
        Histogram h = total;
        return String.format("n=%d  avg=%.2fms  p50=%.2fms  p90=%.2fms  p99=%.2fms  p99.9=%.2fms  max=%.2fms",
                h.getTotalCount(), h.getMean() / 1000, h.getValueAtPercentile(50) / 1000.0,
                h.getValueAtPercentile(90) / 1000.0, h.getValueAtPercentile(99) / 1000.0,
                h.getValueAtPercentile(99.9) / 1000.0, h.getMaxValue() / 1000.0);
    }
}
