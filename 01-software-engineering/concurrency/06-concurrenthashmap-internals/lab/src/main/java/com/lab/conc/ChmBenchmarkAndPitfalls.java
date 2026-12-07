package com.lab.conc;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;

/**
 * Benchmarks ConcurrentHashMap vs Collections.synchronizedMap under concurrent workloads
 * and reproduces recursive & cyclic computeIfAbsent traps.
 */
public final class ChmBenchmarkAndPitfalls {

    private ChmBenchmarkAndPitfalls() {
    }

    public record MapBenchmarkResult(
            String scenario,
            String mapType,
            int threads,
            long totalOps,
            long elapsedMs) {
    }

    public record RecursiveUpdateOutcome(
            int hashAa,
            int hashBb,
            String exceptionClass,
            String exceptionMessage) {
    }

    public static MapBenchmarkResult runMixedBenchmark(
            String scenario,
            String mapType,
            Map<Integer, Integer> map,
            int keySpace,
            int threads,
            int opsPerThread,
            int writePercent) throws InterruptedException {

        map.clear();
        for (int i = 0; i < keySpace; i++) {
            map.put(i, i);
        }

        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneGate = new CountDownLatch(threads);
        LongAdder sink = new LongAdder();

        for (int t = 0; t < threads; t++) {
            final int seed = t + 1;
            Thread worker = new Thread(() -> {
                try {
                    startGate.await();
                    int state = seed * 0x9E3779B9;
                    long localSum = 0;
                    for (int i = 0; i < opsPerThread; i++) {
                        state ^= (state << 13);
                        state ^= (state >>> 17);
                        state ^= (state << 5);
                        int key = (state & 0x7FFF_FFFF) % keySpace;
                        if (writePercent > 0 && ((state & 0xFF) % 100) < writePercent) {
                            map.put(key, state);
                        } else {
                            Integer v = map.get(key);
                            if (v != null) {
                                localSum += v;
                            }
                        }
                    }
                    sink.add(localSum);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneGate.countDown();
                }
            }, "bench-" + mapType + "-" + t);
            worker.start();
        }

        long startNs = System.nanoTime();
        startGate.countDown();
        doneGate.await();
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs);

        return new MapBenchmarkResult(scenario, mapType, threads, (long) threads * opsPerThread, elapsedMs);
    }

    public static List<MapBenchmarkResult> compareChmVsSynchronizedMap(int threads, int opsPerThread)
            throws InterruptedException {
        List<MapBenchmarkResult> results = new ArrayList<>();
        int keySpace = 4_096;

        Map<Integer, Integer> syncReadOnly = Collections.synchronizedMap(new HashMap<>());
        Map<Integer, Integer> chmReadOnly = new ConcurrentHashMap<>();
        results.add(runMixedBenchmark("100% Read", "synchronizedMap", syncReadOnly, keySpace, threads, opsPerThread, 0));
        results.add(runMixedBenchmark("100% Read", "ConcurrentHashMap", chmReadOnly, keySpace, threads, opsPerThread, 0));

        Map<Integer, Integer> syncMixed = Collections.synchronizedMap(new HashMap<>());
        Map<Integer, Integer> chmMixed = new ConcurrentHashMap<>();
        results.add(runMixedBenchmark("90% Read / 10% Write", "synchronizedMap", syncMixed, keySpace, threads, opsPerThread, 10));
        results.add(runMixedBenchmark("90% Read / 10% Write", "ConcurrentHashMap", chmMixed, keySpace, threads, opsPerThread, 10));

        return results;
    }

    /**
     * Reproduces same-bin recursive computeIfAbsent using colliding hashes "Aa" (2112) and "BB" (2112).
     * In JDK 8 this hung indefinitely on the ReservationNode monitor; JDK 9-21 throws IllegalStateException.
     */
    public static RecursiveUpdateOutcome reproduceSameThreadRecursiveComputeIfAbsent() {
        ConcurrentHashMap<String, Integer> map = new ConcurrentHashMap<>();
        String k1 = "Aa";
        String k2 = "BB";
        try {
            map.computeIfAbsent(k1, key -> map.computeIfAbsent(k2, inner -> 99) + 1);
            return new RecursiveUpdateOutcome(k1.hashCode(), k2.hashCode(), "NONE", "No exception");
        } catch (Throwable t) {
            return new RecursiveUpdateOutcome(
                    k1.hashCode(),
                    k2.hashCode(),
                    t.getClass().getSimpleName(),
                    t.getMessage());
        }
    }

    /**
     * Standalone child-process helper proving two threads running mutual computeIfAbsent("K1" <-> "K2")
     * still trigger a genuine bin-level monitor deadlock even on JDK 21.
     */
    public static String runCrossThreadDeadlockProbeInThisProcess() throws InterruptedException {
        ConcurrentHashMap<String, Integer> map = new ConcurrentHashMap<>();
        CountDownLatch bothEntered = new CountDownLatch(2);

        Thread t1 = new Thread(() -> map.computeIfAbsent("KEY-ALPHA", k -> {
            bothEntered.countDown();
            awaitQuietly(bothEntered);
            return map.computeIfAbsent("KEY-BETA", k2 -> 2) + 1;
        }), "chm-dl-1");

        Thread t2 = new Thread(() -> map.computeIfAbsent("KEY-BETA", k -> {
            bothEntered.countDown();
            awaitQuietly(bothEntered);
            return map.computeIfAbsent("KEY-ALPHA", k2 -> 1) + 1;
        }), "chm-dl-2");

        t1.setDaemon(true);
        t2.setDaemon(true);
        t1.start();
        t2.start();

        bothEntered.await(1, TimeUnit.SECONDS);
        ThreadMXBean mx = ManagementFactory.getThreadMXBean();
        long[] deadlockedIds = null;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (System.nanoTime() < deadline) {
            deadlockedIds = mx.findDeadlockedThreads();
            if (deadlockedIds != null && deadlockedIds.length >= 2) {
                break;
            }
            Thread.sleep(10);
        }
        if (deadlockedIds == null) {
            return "No deadlock detected within 2s";
        }
        ThreadInfo[] infos = mx.getThreadInfo(deadlockedIds, true, true);
        StringBuilder sb = new StringBuilder();
        sb.append("Deadlocked threads detected: ").append(infos.length);
        for (ThreadInfo ti : infos) {
            sb.append(" | ").append(ti.getThreadName())
                    .append(" [").append(ti.getThreadState()).append("]")
                    .append(" lock=").append(ti.getLockName());
        }
        return sb.toString();
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
