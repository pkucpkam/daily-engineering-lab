package lab.performance.jmh;

/**
 * Phần 1 của lab: benchmark tự viết sai thế nào. Phần 2 (JMH thật) chạy bằng:
 *   mvn -q -DskipTests package && java -jar target/benchmarks.jar
 */
public final class JmhLabRunner {

    public static void main(String[] args) {
        long[] sink = new long[1];
        System.out.println("== 1. Dead-code: hàm mix() trong vòng lặp tự viết (5 lần, 50 triệu vòng mỗi lần)");
        for (int round = 1; round <= 5; round++) {
            System.out.printf("   lần %d: bỏ kết quả = %6.3f ns/op   dùng kết quả = %6.3f ns/op%n",
                    round, NaiveTiming.deadLoopNsPerOp(50_000_000), NaiveTiming.liveLoopNsPerOp(50_000_000, sink));
        }
        System.out.println("   (sink = " + sink[0] + ")");

        System.out.println();
        System.out.println("== 2. Warmup: StringBuilder nối 1.000 phần tử, lần đầu vs sau 20.000 lần chạy");
        double[] cw = NaiveTiming.coldVsWarmMicros(1_000, 20_000);
        System.out.printf("   lần đầu: %.1f µs   sau warmup: %.1f µs   (chênh %.0f lần)%n", cw[0], cw[1], cw[0] / cw[1]);
        System.out.println();
        System.out.println("Tiếp theo: mvn -q -DskipTests package && java -jar target/benchmarks.jar");
    }
}
