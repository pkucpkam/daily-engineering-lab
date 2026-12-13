package lab.performance.queueing;

/**
 * PERF-03: (1) latency theo utilization trong M/M/1, kiểm Little's Law; (2) 10.000 request xếp hàng ở đâu.
 * Chạy: mvn -q compile exec:java
 */
public final class QueueingLabRunner {

    public static void main(String[] args) {
        System.out.println("== M/M/1, S = 10ms. Little: L (đo bằng tích phân) so với λ·W");
        System.out.println("   ρ     W đo (ms)  W lý thuyết  W/S    p99 (ms)   L đo     λ·W");
        for (double rho : new double[]{0.3, 0.5, 0.7, 0.8, 0.9, 0.95, 0.99}) {
            int n = rho >= 0.95 ? 4_000_000 : 1_000_000;
            MM1Simulator.Result r = MM1Simulator.simulate(rho, 10, n, 2026);
            System.out.printf("  %.2f  %9.1f  %11.1f  %5.1f  %9.1f  %7.2f  %7.2f%n",
                    rho, r.meanResponseTime(), r.theoryMeanResponse(), r.meanResponseTime() / 10,
                    r.p99ResponseTime(), r.timeAvgInSystem(), r.littleL());
        }

        System.out.println();
        System.out.println("== 10.000 request cùng lúc; mỗi request CPU 2ms + DB 10ms (giữ connection)");
        System.out.println("   threads  conns   chờ thread(avg)  chờ conn(avg)  resp(avg)  xong hết   đỉnh chờ thread  đỉnh chờ conn  req/s");
        int[][] configs = {{200, 20}, {1000, 20}, {200, 40}, {20, 20}};
        for (int[] c : configs) {
            HiddenQueues.Result r = HiddenQueues.simulate(10_000, c[0], c[1], 2, 10);
            System.out.printf("   %7d  %5d   %13.0fms  %11.0fms  %7.0fms  %7.0fms   %15d  %13d  %5.0f%n",
                    r.threads(), r.connections(), r.avgWaitThreadMs(), r.avgWaitConnMs(), r.avgResponseMs(),
                    r.makespanMs(), r.peakWaitingForThread(), r.peakWaitingForConn(), r.throughputPerSec());
        }
    }
}
