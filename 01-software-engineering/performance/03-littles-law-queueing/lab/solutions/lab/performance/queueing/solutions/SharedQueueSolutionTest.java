package lab.performance.queueing.solutions;

import org.junit.jupiter.api.Test;

import java.util.PriorityQueue;
import java.util.SplittableRandom;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * E7: cùng 2 server, cùng tổng tải ρ = 0,8.
 *  (a) một hàng chung, server nào rảnh lấy việc (M/M/2) — như một ThreadPoolExecutor 2 thread
 *  (b) hai hàng riêng, chia ngẫu nhiên (2 × M/M/1) — như load balancer random tới 2 instance 1 thread
 */
class SharedQueueSolutionTest {

    static double exp(SplittableRandom r, double mean) {
        return -mean * Math.log(1 - r.nextDouble());
    }

    static double sharedQueue(int servers, double rho, double serviceMs, int n, long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        double lambda = rho * servers / serviceMs;
        PriorityQueue<Double> free = new PriorityQueue<>();
        for (int i = 0; i < servers; i++) free.add(0.0);
        double t = 0, sum = 0;
        for (int i = 0; i < n; i++) {
            t += exp(r, 1 / lambda);
            double start = Math.max(t, free.poll());   // FIFO: việc đến trước lấy server rảnh sớm nhất
            double done = start + exp(r, serviceMs);
            free.add(done);
            if (i >= n / 10) sum += done - t;
        }
        return sum / (n - n / 10);
    }

    static double separateQueues(int servers, double rho, double serviceMs, int n, long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        double lambda = rho * servers / serviceMs;
        double[] freeAt = new double[servers];
        double t = 0, sum = 0;
        for (int i = 0; i < n; i++) {
            t += exp(r, 1 / lambda);
            int k = r.nextInt(servers);                  // chia ngẫu nhiên, không biết server nào rảnh
            double start = Math.max(t, freeAt[k]);
            freeAt[k] = start + exp(r, serviceMs);
            if (i >= n / 10) sum += freeAt[k] - t;
        }
        return sum / (n - n / 10);
    }

    @Test
    void oneSharedQueueBeatsSeparateQueuesAtTheSameUtilization() {
        double shared = sharedQueue(2, 0.8, 10, 1_000_000, 5);
        double separate = separateQueues(2, 0.8, 10, 1_000_000, 5);
        System.out.printf("ρ=0.8, S=10ms: hàng chung W = %.1fms, hai hàng riêng W = %.1fms%n", shared, separate);
        // lý thuyết M/M/2: W = S / (1 − ρ²) = 27,8ms ; M/M/1: W = S / (1 − ρ) = 50ms
        assertThat(shared).isBetween(25.0, 31.0);
        assertThat(separate).isBetween(45.0, 55.0);
    }
}
