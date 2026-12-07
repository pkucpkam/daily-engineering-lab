package lab.concurrency.monitor;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runner thực nghiệm cho CONC-02:
 * 1) Đo Counter 4 cách: plain vs volatile vs synchronized vs AtomicLong (8 threads x 200.000)
 * 2) Kiểm chứng static synchronized vs instance synchronized không dùng chung lock
 * 3) Kiểm chứng BoundedBuffer wait/notifyAll với 3 producers & 3 consumers.
 */
public final class MonitorLabRunner {

    public static void main(String[] args) throws Exception {
        System.out.println("=== [1] Counter 4 cach (8 threads x 200.000 = 1.600.000 ky vong) ===");
        FourWayCounterBenchmark bench = new FourWayCounterBenchmark();
        // Warmup ngắn
        bench.runPlain(2, 10_000);
        bench.runVolatile(2, 10_000);
        bench.runSynchronized(2, 10_000);
        bench.runAtomicLong(2, 10_000);

        int threads = 8;
        int perThread = 200_000;
        var results = List.of(
                bench.runPlain(threads, perThread),
                bench.runVolatile(threads, perThread),
                bench.runSynchronized(threads, perThread),
                bench.runAtomicLong(threads, perThread)
        );
        for (var r : results) {
            System.out.printf("%-14s -> actual=%,10d / %,10d | lost=%,9d | time=%3d ms%n",
                    r.name(), r.actual(), r.expected(), r.lostUpdates(), r.elapsedMs());
        }

        System.out.println("\n=== [2] Reentrancy & Static vs Instance Lock ===");
        StaticVsInstanceLockDemo demo = new StaticVsInstanceLockDemo();
        System.out.println("Reentrant outer->inner(+42): " + demo.outerReentrant(42));

        CountDownLatch staticEntered = new CountDownLatch(1);
        CountDownLatch instanceEntered = new CountDownLatch(1);
        boolean[] ranConcurrently = {false};
        Thread tStatic = new Thread(() -> {
            try {
                ranConcurrently[0] = StaticVsInstanceLockDemo.holdStaticClassLockAndAwait(staticEntered, instanceEntered);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        tStatic.start();
        staticEntered.await();
        demo.enterInstanceLock(instanceEntered);
        tStatic.join();
        System.out.println("static synchronized va instance synchronized chay SONG SONG (khac lock!): " + ranConcurrently[0]);

        System.out.println("\n=== [3] BoundedBuffer wait/notifyAll (3 producers x 3 consumers) ===");
        BoundedBufferWaitNotify<Integer> buffer = new BoundedBufferWaitNotify<>(8);
        int itemsPerProducer = 500;
        AtomicInteger consumedSum = new AtomicInteger();
        List<Thread> workers = new ArrayList<>();
        for (int p = 0; p < 3; p++) {
            Thread prod = new Thread(() -> {
                try {
                    for (int i = 1; i <= itemsPerProducer; i++) {
                        buffer.put(1);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            workers.add(prod);
            prod.start();
        }
        for (int c = 0; c < 3; c++) {
            Thread cons = new Thread(() -> {
                try {
                    for (int i = 0; i < itemsPerProducer; i++) {
                        consumedSum.addAndGet(buffer.take());
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            workers.add(cons);
            cons.start();
        }
        for (Thread w : workers) {
            w.join();
        }
        System.out.println("Total consumed = " + consumedSum.get() + " (expected=" + (3 * itemsPerProducer) + ")");
    }
}
