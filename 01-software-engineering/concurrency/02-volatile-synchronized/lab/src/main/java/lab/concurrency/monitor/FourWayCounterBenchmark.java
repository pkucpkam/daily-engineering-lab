package lab.concurrency.monitor;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Thí nghiệm 4 kiểu bộ đếm dưới tải đồng thời:
 * 1) plain long (mất dữ liệu + thiếu visibility)
 * 2) volatile long (VẪN mất dữ liệu vì count++ không nguyên tử!)
 * 3) synchronized (chính xác tuyệt đối)
 * 4) AtomicLong (chính xác tuyệt đối bằng CAS)
 */
public final class FourWayCounterBenchmark {

    public record CounterOutcome(String name, long expected, long actual, long elapsedMs) {
        public long lostUpdates() {
            return expected - actual;
        }
    }

    private long plainCount = 0;
    private volatile long volatileCount = 0;
    private long syncCount = 0;
    private final Object syncLock = new Object();
    private final AtomicLong atomicCount = new AtomicLong(0);

    public CounterOutcome runPlain(int threads, int incrementsPerThread) throws InterruptedException {
        plainCount = 0;
        long ms = runConcurrent(threads, () -> {
            for (int i = 0; i < incrementsPerThread; i++) {
                plainCount++;
            }
        });
        return new CounterOutcome("plain long", (long) threads * incrementsPerThread, plainCount, ms);
    }

    public CounterOutcome runVolatile(int threads, int incrementsPerThread) throws InterruptedException {
        volatileCount = 0;
        long ms = runConcurrent(threads, () -> {
            for (int i = 0; i < incrementsPerThread; i++) {
                volatileCount++;
            }
        });
        return new CounterOutcome("volatile long", (long) threads * incrementsPerThread, volatileCount, ms);
    }

    public CounterOutcome runSynchronized(int threads, int incrementsPerThread) throws InterruptedException {
        syncCount = 0;
        long ms = runConcurrent(threads, () -> {
            for (int i = 0; i < incrementsPerThread; i++) {
                synchronized (syncLock) {
                    syncCount++;
                }
            }
        });
        return new CounterOutcome("synchronized", (long) threads * incrementsPerThread, syncCount, ms);
    }

    public CounterOutcome runAtomicLong(int threads, int incrementsPerThread) throws InterruptedException {
        atomicCount.set(0);
        long ms = runConcurrent(threads, () -> {
            for (int i = 0; i < incrementsPerThread; i++) {
                atomicCount.incrementAndGet();
            }
        });
        return new CounterOutcome("AtomicLong", (long) threads * incrementsPerThread, atomicCount.get(), ms);
    }

    private long runConcurrent(int threads, Runnable work) throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        Thread[] workers = new Thread[threads];
        for (int t = 0; t < threads; t++) {
            workers[t] = new Thread(() -> {
                ready.countDown();
                try {
                    start.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                work.run();
            }, "counter-worker-" + t);
            workers[t].start();
        }
        ready.await();
        long t0 = System.nanoTime();
        start.countDown();
        for (Thread w : workers) {
            w.join();
        }
        return (System.nanoTime() - t0) / 1_000_000;
    }
}
