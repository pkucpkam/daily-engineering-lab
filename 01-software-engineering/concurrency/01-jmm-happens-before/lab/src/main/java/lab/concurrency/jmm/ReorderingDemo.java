package lab.concurrency.jmm;

import java.util.concurrent.CyclicBarrier;

/**
 * Thí nghiệm StoreLoad Reordering kinh điển của JMM:
 * Thread 1: x = 1; r1 = y;
 * Thread 2: y = 1; r2 = x;
 *
 * <p>Không có volatile/fence giữa lệnh ghi và lệnh đọc, CPU Store Buffer (ngay trên x86 TSO!)
 * cho phép lệnh đọc y/x vượt lên trước khi lệnh ghi x/y được flush tới cache các core khác -> xuất hiện (r1 == 0 && r2 == 0)!
 */
public final class ReorderingDemo {

    private static int x = 0;
    private static int y = 0;
    private static int r1 = 0;
    private static int r2 = 0;

    private static volatile int vx = 0;
    private static volatile int vy = 0;
    private static int vr1 = 0;
    private static int vr2 = 0;

    public record ReorderReport(int plainIterations, int zeroZeroPlainCount, int volatileIterations, int zeroZeroVolatileCount) {
    }

    public static ReorderReport runExperiment(int iterations) throws Exception {
        int plainZeroZero = runPlainRounds(iterations);
        int volatileRounds = Math.min(iterations, 10_000);
        int volatileZeroZero = runVolatileRounds(volatileRounds);
        return new ReorderReport(iterations, plainZeroZero, volatileRounds, volatileZeroZero);
    }

    private static int runPlainRounds(int iterations) throws Exception {
        int zeroZero = 0;
        CyclicBarrier start = new CyclicBarrier(3);
        CyclicBarrier end = new CyclicBarrier(3);

        Thread t1 = new Thread(() -> {
            try {
                for (int i = 0; i < iterations; i++) {
                    start.await();
                    x = 1;
                    r1 = y;
                    end.await();
                }
            } catch (Exception ignored) {
            }
        }, "reorder-t1");

        Thread t2 = new Thread(() -> {
            try {
                for (int i = 0; i < iterations; i++) {
                    start.await();
                    y = 1;
                    r2 = x;
                    end.await();
                }
            } catch (Exception ignored) {
            }
        }, "reorder-t2");

        t1.start();
        t2.start();
        for (int i = 0; i < iterations; i++) {
            x = 0;
            y = 0;
            r1 = 0;
            r2 = 0;
            start.await();
            end.await();
            if (r1 == 0 && r2 == 0) {
                zeroZero++;
            }
        }
        t1.join(2000);
        t2.join(2000);
        return zeroZero;
    }

    private static int runVolatileRounds(int iterations) throws Exception {
        int zeroZero = 0;
        CyclicBarrier start = new CyclicBarrier(3);
        CyclicBarrier end = new CyclicBarrier(3);

        Thread t1 = new Thread(() -> {
            try {
                for (int i = 0; i < iterations; i++) {
                    start.await();
                    vx = 1;
                    vr1 = vy;
                    end.await();
                }
            } catch (Exception ignored) {
            }
        }, "vreorder-t1");

        Thread t2 = new Thread(() -> {
            try {
                for (int i = 0; i < iterations; i++) {
                    start.await();
                    vy = 1;
                    vr2 = vx;
                    end.await();
                }
            } catch (Exception ignored) {
            }
        }, "vreorder-t2");

        t1.start();
        t2.start();
        for (int i = 0; i < iterations; i++) {
            vx = 0;
            vy = 0;
            vr1 = 0;
            vr2 = 0;
            start.await();
            end.await();
            if (vr1 == 0 && vr2 == 0) {
                zeroZero++;
            }
        }
        t1.join(2000);
        t2.join(2000);
        return zeroZero;
    }
}
