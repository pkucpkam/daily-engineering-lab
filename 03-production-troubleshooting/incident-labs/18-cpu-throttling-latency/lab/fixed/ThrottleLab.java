import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.*;

/** Mô phỏng CFS quota: mọi thread chung một quỹ CPU, nạp lại mỗi 100 ms. CPU được đốt thật bằng vòng lặp. */
public class ThrottleLab {
    static final double CPU_LIMIT = 2.0;
    static final int GC_THREADS = 2;
    static final int PERIOD_MS = 100;
    static final long SLICE_NS = 500_000;

    static final class CpuQuota {
        private final long quotaNanos = (long) (CPU_LIMIT * PERIOD_MS * 1_000_000);
        private final Lock lock = new ReentrantLock();
        private final Condition refilled = lock.newCondition();
        private long remaining = quotaNanos;
        private boolean throttledThisPeriod;
        long periods, throttled, usedNanos;

        void refill() {
            lock.lock();
            try {
                periods++;
                if (throttledThisPeriod) throttled++;
                throttledThisPeriod = false;
                remaining = Math.min(quotaNanos, remaining + quotaNanos);
                refilled.signalAll();
            } finally {
                lock.unlock();
            }
        }

        void take(long nanos) throws InterruptedException {
            lock.lock();
            try {
                while (remaining <= 0) {
                    throttledThisPeriod = true;
                    refilled.await();
                }
                remaining -= nanos;
                usedNanos += nanos;
            } finally {
                lock.unlock();
            }
        }
    }

    static void burn(CpuQuota quota, double cpuMillis) throws InterruptedException {
        long left = (long) (cpuMillis * 1_000_000);
        while (left > 0) {
            quota.take(SLICE_NS);
            long end = System.nanoTime() + SLICE_NS;
            while (System.nanoTime() < end) Thread.onSpinWait();
            left -= SLICE_NS;
        }
    }

    public static void main(String[] args) throws Exception {
        CpuQuota quota = new CpuQuota();
        List<Long> latencies = Collections.synchronizedList(new ArrayList<>());
        ScheduledExecutorService clock = Executors.newScheduledThreadPool(3);
        ExecutorService gc = Executors.newFixedThreadPool(GC_THREADS);
        ExecutorService web = Executors.newCachedThreadPool();
        clock.scheduleAtFixedRate(quota::refill, PERIOD_MS, PERIOD_MS, TimeUnit.MILLISECONDS);
        clock.scheduleAtFixedRate(() -> {                       // GC: tổng 96 ms CPU, chia cho GC_THREADS
            for (int i = 0; i < GC_THREADS; i++) gc.submit(() -> { burn(quota, 96.0 / GC_THREADS); return null; });
        }, 1_000, 2_000, TimeUnit.MILLISECONDS);
        clock.scheduleAtFixedRate(() -> {                       // 20 request/giây, mỗi request 8 ms CPU
            long start = System.nanoTime();
            web.submit(() -> {
                burn(quota, 8);
                latencies.add((System.nanoTime() - start) / 1_000_000);
                return null;
            });
        }, 0, 50, TimeUnit.MILLISECONDS);

        long begin = System.nanoTime();
        Thread.sleep(20_000);
        double wallNanos = System.nanoTime() - begin;
        List<Long> sorted = new ArrayList<>(latencies);
        Collections.sort(sorted);
        int n = sorted.size();
        System.out.printf(Locale.ROOT, "limit=%.1f gcThreads=%d requests=%d%n", CPU_LIMIT, GC_THREADS, n);
        System.out.printf(Locale.ROOT, "cpu usage avg = %.2f core (%.0f%% of limit)%n", quota.usedNanos / wallNanos, 100 * quota.usedNanos / wallNanos / CPU_LIMIT);
        System.out.printf(Locale.ROOT, "latency ms: p50=%d p90=%d p95=%d p99=%d max=%d%n", sorted.get(n / 2), sorted.get(n * 90 / 100),
                sorted.get(n * 95 / 100), sorted.get(n * 99 / 100), sorted.get(n - 1));
        System.out.printf(Locale.ROOT, "cpu.stat: nr_periods=%d nr_throttled=%d (%.0f%%)%n", quota.periods, quota.throttled, 100.0 * quota.throttled / quota.periods);
        System.exit(0);
    }
}
