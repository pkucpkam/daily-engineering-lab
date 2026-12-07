package com.lab.conc;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Benchmarks thread pool sizing across CPU-bound vs IO-bound workloads,
 * including downstream DB connection-pool bottlenecking.
 */
public final class PoolSizingSimulator {

    private PoolSizingSimulator() {
    }

    public record SizingMeasurement(String workload, int poolThreads, long elapsedMs, long checksum) {
    }

    public static List<SizingMeasurement> measureCpuBound(int taskCount, int workIterationsPerTask, int[] poolSizes)
            throws InterruptedException {
        List<SizingMeasurement> results = new ArrayList<>();
        for (int poolSize : poolSizes) {
            ExecutorService pool = Executors.newFixedThreadPool(poolSize);
            CountDownLatch done = new CountDownLatch(taskCount);
            AtomicLong sink = new AtomicLong();
            long start = System.nanoTime();
            for (int t = 0; t < taskCount; t++) {
                final int seed = t + 1;
                pool.execute(() -> {
                    long x = seed * 0x9E3779B97F4A7C15L;
                    for (int i = 0; i < workIterationsPerTask; i++) {
                        x ^= (x << 13);
                        x ^= (x >>> 7);
                        x ^= (x << 17);
                    }
                    sink.addAndGet(x & 0xFF);
                    done.countDown();
                });
            }
            done.await();
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            pool.shutdown();
            pool.awaitTermination(5, TimeUnit.SECONDS);
            results.add(new SizingMeasurement("CPU-bound", poolSize, elapsedMs, sink.get()));
        }
        return results;
    }

    /**
     * Simulates calling DB/HTTP IO (sleepMs wait) optionally constrained by a HikariCP-like connection pool.
     */
    public static List<SizingMeasurement> measureIoBound(
            int taskCount,
            long ioWaitMs,
            int downstreamConnectionLimit,
            int[] poolSizes) throws InterruptedException {
        String label = downstreamConnectionLimit > 0
                ? "IO-bound (DB pool=" + downstreamConnectionLimit + ")"
                : "IO-bound (unbounded downstream)";
        List<SizingMeasurement> results = new ArrayList<>();
        for (int poolSize : poolSizes) {
            ExecutorService pool = Executors.newFixedThreadPool(poolSize);
            Semaphore dbConnections = downstreamConnectionLimit > 0 ? new Semaphore(downstreamConnectionLimit) : null;
            CountDownLatch done = new CountDownLatch(taskCount);
            AtomicLong completed = new AtomicLong();
            long start = System.nanoTime();

            for (int t = 0; t < taskCount; t++) {
                pool.execute(() -> {
                    try {
                        if (dbConnections != null) {
                            dbConnections.acquire();
                        }
                        try {
                            Thread.sleep(ioWaitMs);
                        } finally {
                            if (dbConnections != null) {
                                dbConnections.release();
                            }
                        }
                        completed.incrementAndGet();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            done.await();
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            pool.shutdown();
            pool.awaitTermination(5, TimeUnit.SECONDS);
            results.add(new SizingMeasurement(label, poolSize, elapsedMs, completed.get()));
        }
        return results;
    }
}
