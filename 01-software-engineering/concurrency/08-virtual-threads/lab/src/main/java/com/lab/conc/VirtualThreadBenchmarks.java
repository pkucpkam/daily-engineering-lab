package com.lab.conc;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Compares simulated HTTP IO throughput across Platform ThreadPool(200) vs Virtual Threads,
 * demonstrates DB pool(20) & CPU-bound limits where Virtual Threads do NOT speed up,
 * and demonstrates ThreadLocal multiplication + synchronized pinning vs ReentrantLock.
 */
public final class VirtualThreadBenchmarks {

    private VirtualThreadBenchmarks() {
    }

    public record ThroughputResult(
            String mode,
            int requestCount,
            long elapsedMs,
            int distinctThreadCount,
            int threadLocalObjectsCreated) {
    }

    /**
     * Runs concurrent IO-bound requests (sleep simulate network latency).
     */
    public static ThroughputResult runSimulatedIoRequests(
            String label,
            ExecutorService executor,
            int requests,
            long ioWaitMs,
            int dbConnectionLimit) throws Exception {

        Semaphore dbPool = dbConnectionLimit > 0 ? new Semaphore(dbConnectionLimit) : null;
        Set<Long> seenThreadIds = ConcurrentHashMap.newKeySet();
        ThreadLocal<byte[]> perThreadBuffer = ThreadLocal.withInitial(() -> new byte[64]);
        Set<byte[]> distinctBuffers = ConcurrentHashMap.newKeySet();

        long startNs = System.nanoTime();
        List<Future<?>> futures = new ArrayList<>(requests);
        try {
            for (int i = 0; i < requests; i++) {
                futures.add(executor.submit(() -> {
                    seenThreadIds.add(Thread.currentThread().threadId());
                    distinctBuffers.add(perThreadBuffer.get());
                    try {
                        if (dbPool != null) {
                            dbPool.acquire();
                        }
                        try {
                            Thread.sleep(ioWaitMs);
                        } finally {
                            if (dbPool != null) {
                                dbPool.release();
                            }
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    return null;
                }));
            }
            for (Future<?> f : futures) {
                f.get();
            }
        } finally {
            executor.shutdown();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs);
        return new ThroughputResult(label, requests, elapsedMs, seenThreadIds.size(), distinctBuffers.size());
    }

    /**
     * Benchmarks CPU-bound hashing tasks on Platform(N_cpu) vs Virtual Threads.
     */
    public static ThroughputResult runCpuBoundWorkload(
            String label,
            ExecutorService executor,
            int tasks,
            int iterationsPerTask) throws Exception {
        long startNs = System.nanoTime();
        List<Future<Long>> futures = new ArrayList<>(tasks);
        try {
            for (int t = 0; t < tasks; t++) {
                final int seed = t + 1;
                futures.add(executor.submit(() -> {
                    long x = seed * 0x9E3779B97F4A7C15L;
                    for (int i = 0; i < iterationsPerTask; i++) {
                        x ^= (x << 13);
                        x ^= (x >>> 7);
                        x ^= (x << 17);
                    }
                    return x;
                }));
            }
            for (Future<Long> f : futures) {
                f.get();
            }
        } finally {
            executor.shutdown();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs);
        return new ThroughputResult(label, tasks, elapsedMs, 0, 0);
    }

    /**
     * Triggers JDK 21 Virtual Thread pinning when blocking inside synchronized,
     * contrasted against clean unmounting with ReentrantLock.
     */
    public static void triggerSynchronizedPinningVsReentrantLock() throws InterruptedException {
        Object monitorLock = new Object();
        ReentrantLock reentrantLock = new ReentrantLock();

        Thread pinnedVt = Thread.ofVirtual().name("vt-pinned").start(() -> {
            synchronized (monitorLock) {
                sleepQuietly(35);
            }
        });
        pinnedVt.join();

        Thread cleanVt = Thread.ofVirtual().name("vt-reentrant").start(() -> {
            reentrantLock.lock();
            try {
                sleepQuietly(35);
            } finally {
                reentrantLock.unlock();
            }
        });
        cleanVt.join();

        // Also show carrier starvation when parallelism+2 virtual threads pin inside individual synchronized monitors
        int carrierCount = Runtime.getRuntime().availableProcessors();
        CountDownLatch allPinned = new CountDownLatch(carrierCount);
        List<Thread> hogs = new ArrayList<>(carrierCount);
        for (int i = 0; i < carrierCount; i++) {
            Object perVtLock = new Object();
            Thread hog = Thread.ofVirtual().name("vt-hog-" + i).start(() -> {
                synchronized (perVtLock) {
                    allPinned.countDown();
                    sleepQuietly(120);
                }
            });
            hogs.add(hog);
        }
        allPinned.await(1, TimeUnit.SECONDS);
        long startVictim = System.nanoTime();
        Thread victim = Thread.ofVirtual().name("vt-victim").start(() -> {
            // Simple work waiting only for a free carrier thread
        });
        victim.join();
        long victimDelayMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startVictim);
        for (Thread h : hogs) {
            h.join();
        }
        System.out.println("Carrier starvation victim delay while " + carrierCount
                + " VTs pinned inside synchronized(120ms): " + victimDelayMs + " ms");
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
