package lab.performance.latency;

import org.HdrHistogram.Histogram;

/**
 * PERF-02: cùng một service, hai load generator → hai câu chuyện khác nhau. Sau đó: tail latency khi fan-out.
 * Chạy: mvn -q compile exec:java
 */
public final class LatencyLabRunner {

    public static final long SERVICE_US = 1_000;          // 1ms mỗi request
    public static final long STALL_EVERY_US = 10_000_000; // mỗi 10 giây...
    public static final long STALL_US = 500_000;          // ...đứng hình 500ms
    public static final long INTERVAL_US = 10_000;        // 100 req/s
    public static final long DURATION_US = 120_000_000;   // 2 phút (ảo)

    static StallingService service() {
        return new StallingService(SERVICE_US, STALL_EVERY_US, STALL_US);
    }

    static String row(String name, Histogram h) {
        return String.format("%-28s n=%6d  avg=%8.2f  p50=%7.2f  p90=%7.2f  p99=%7.2f  p99.9=%7.2f  max=%7.2f  (ms)",
                name, h.getTotalCount(), h.getMean() / 1000, h.getValueAtPercentile(50) / 1000.0,
                h.getValueAtPercentile(90) / 1000.0, h.getValueAtPercentile(99) / 1000.0,
                h.getValueAtPercentile(99.9) / 1000.0, h.getMaxValue() / 1000.0);
    }

    public static void main(String[] args) {
        System.out.println("== Coordinated omission: service 1ms, đứng hình 500ms mỗi 10s, tải 100 req/s, 2 phút");
        System.out.println(row("closed loop (CO)", LoadGenerators.closedLoop(service(), INTERVAL_US, DURATION_US)));
        System.out.println(row("closed loop + CO correction", LoadGenerators.closedLoopCorrected(service(), INTERVAL_US, DURATION_US)));
        System.out.println(row("open loop (intended start)", LoadGenerators.openLoop(service(), INTERVAL_US, DURATION_US)));
        System.out.printf("   thời gian server đứng hình: %.1f%% → một người dùng ngẫu nhiên có %.1f%% khả năng gặp pause%n",
                100.0 * STALL_US / STALL_EVERY_US, 100.0 * STALL_US / STALL_EVERY_US);

        System.out.println();
        System.out.println("== Fan-out: mỗi backend p99 ≈ 100ms, request gọi song song N backend, chờ tất cả");
        System.out.println(row("1 backend (tham chiếu)", FanOut.simulate(1, 100_000, 42)[0]));
        for (int n : new int[]{10, 100}) {
            Histogram fan = FanOut.simulate(n, n == 100 ? 20_000 : 100_000, 42)[1];
            System.out.println(row("fan-out N=" + n, fan));
            System.out.printf("   P(≥1 backend chậm hơn p99 của nó) = 1 − 0.99^%d = %.1f%%%n", n, 100 * FanOut.probAtLeastOneSlow(n, 0.99));
        }
    }
}
