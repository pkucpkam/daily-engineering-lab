package com.lab.conc;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Visualizes ThreadPoolExecutor internal state transitions (core -> queue -> max -> reject)
 * and demonstrates why core=10, max=100 with an unbounded LinkedBlockingQueue never scales past 10.
 */
public final class ThreadPoolBehaviorVisualizer {

    private ThreadPoolBehaviorVisualizer() {
    }

    public record SubmissionSnapshot(
            int taskNumber,
            int poolSize,
            int activeCount,
            int queueSize,
            int largestPoolSize,
            String status) {
    }

    public record RejectionObservation(
            String policyName,
            String detail,
            boolean callerExecutedTask,
            boolean orphanFutureTimedOut) {
    }

    /**
     * Submits controlled tasks held behind a latch so queue & worker transitions are deterministic.
     */
    public static List<SubmissionSnapshot> traceBurst(
            int corePoolSize,
            int maxPoolSize,
            BlockingQueue<Runnable> workQueue,
            int totalTasks) throws InterruptedException {

        AtomicInteger seq = new AtomicInteger();
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                corePoolSize,
                maxPoolSize,
                1,
                TimeUnit.SECONDS,
                workQueue,
                r -> new Thread(r, "pool-worker-" + seq.incrementAndGet()),
                new ThreadPoolExecutor.AbortPolicy());

        CountDownLatch releaseWorkers = new CountDownLatch(1);
        CountDownLatch startedInitial = new CountDownLatch(Math.min(corePoolSize, totalTasks));
        List<SubmissionSnapshot> snapshots = new ArrayList<>(totalTasks);

        try {
            for (int i = 1; i <= totalTasks; i++) {
                String status;
                try {
                    executor.execute(() -> {
                        startedInitial.countDown();
                        try {
                            releaseWorkers.await(2, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    });
                    // Wait until core slots actually start their first tasks so activeCount is accurate
                    if (i <= corePoolSize) {
                        awaitUntilWorkerStarts(executor, i);
                    }
                    status = "ACCEPTED";
                } catch (RejectedExecutionException ex) {
                    status = "REJECTED";
                }
                snapshots.add(new SubmissionSnapshot(
                        i,
                        executor.getPoolSize(),
                        executor.getActiveCount(),
                        executor.getQueue().size(),
                        executor.getLargestPoolSize(),
                        status));
            }
            return snapshots;
        } finally {
            releaseWorkers.countDown();
            executor.shutdown();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    private static void awaitUntilWorkerStarts(ThreadPoolExecutor executor, int expectedPoolSize)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(500);
        while (executor.getPoolSize() < expectedPoolSize && System.nanoTime() < deadline) {
            Thread.sleep(2);
        }
    }

    /**
     * Compares all 4 built-in RejectedExecutionHandler strategies when pool capacity is exhausted.
     */
    public static List<RejectionObservation> compareRejectionPolicies() throws InterruptedException {
        List<RejectionObservation> observations = new ArrayList<>();
        observations.add(testPolicy("AbortPolicy", new ThreadPoolExecutor.AbortPolicy()));
        observations.add(testPolicy("CallerRunsPolicy", new ThreadPoolExecutor.CallerRunsPolicy()));
        observations.add(testPolicy("DiscardPolicy", new ThreadPoolExecutor.DiscardPolicy()));
        observations.add(testPolicy("DiscardOldestPolicy", new ThreadPoolExecutor.DiscardOldestPolicy()));
        return observations;
    }

    private static RejectionObservation testPolicy(String name, RejectedExecutionHandler handler)
            throws InterruptedException {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(
                1, 1, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(1),
                r -> new Thread(r, "tiny-worker"),
                handler);

        CountDownLatch firstTaskStarted = new CountDownLatch(1);
        CountDownLatch releaseFirstTask = new CountDownLatch(1);
        AtomicReference<String> thirdTaskRunner = new AtomicReference<>("none");
        boolean rejected = false;
        boolean orphanTimedOut = false;

        try {
            // Task 1 occupies the single worker thread
            pool.submit(() -> {
                firstTaskStarted.countDown();
                try {
                    releaseFirstTask.await(2, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            firstTaskStarted.await();

            // Task 2 occupies the single queue slot (capacity = 1)
            Future<String> secondFuture = pool.submit(() -> "task-2-done");

            // Task 3 overflows core(1) + queue(1) + max(1)
            Future<String> thirdFuture = null;
            String callerName = Thread.currentThread().getName();
            try {
                thirdFuture = pool.submit(() -> {
                    thirdTaskRunner.set(Thread.currentThread().getName());
                    return "task-3-done";
                });
            } catch (RejectedExecutionException ex) {
                rejected = true;
            }

            releaseFirstTask.countDown();

            boolean callerRan = callerName.equals(thirdTaskRunner.get());
            if ("DiscardPolicy".equals(name) && thirdFuture != null) {
                orphanTimedOut = didFutureTimeOut(thirdFuture);
            } else if ("DiscardOldestPolicy".equals(name)) {
                orphanTimedOut = didFutureTimeOut(secondFuture);
            }

            String detail = rejected
                    ? "Threw RejectedExecutionException immediately"
                    : callerRan
                    ? "Executed task-3 on caller thread '" + thirdTaskRunner.get() + "' (backpressure)"
                    : orphanTimedOut
                    ? "Silently dropped task -> submit().get(80ms) timed out (hang trap!)"
                    : "Completed cleanly";

            return new RejectionObservation(name, detail, callerRan, orphanTimedOut);
        } finally {
            releaseFirstTask.countDown();
            pool.shutdownNow();
            pool.awaitTermination(2, TimeUnit.SECONDS);
        }
    }

    private static boolean didFutureTimeOut(Future<?> future) throws InterruptedException {
        try {
            future.get(80, TimeUnit.MILLISECONDS);
            return false;
        } catch (TimeoutException ex) {
            return true;
        } catch (ExecutionException ex) {
            return false;
        }
    }

    public static String renderQueueExampleSummary(List<SubmissionSnapshot> snapshots) {
        int maxPool = snapshots.stream().mapToInt(SubmissionSnapshot::largestPoolSize).max().orElse(0);
        int maxQueue = snapshots.stream().mapToInt(SubmissionSnapshot::queueSize).max().orElse(0);
        long rejected = snapshots.stream().filter(s -> "REJECTED".equals(s.status())).count();
        return String.format("maxPoolObserved=%d, maxQueueObserved=%d, rejected=%d", maxPool, maxQueue, rejected);
    }

    public static List<SubmissionSnapshot> runUnboundedFixedTrapDemo() throws InterruptedException {
        return traceBurst(10, 100, new LinkedBlockingQueue<>(), 35);
    }

    public static List<SubmissionSnapshot> runBoundedScaleDemo() throws InterruptedException {
        return traceBurst(2, 5, new ArrayBlockingQueue<>(4), 12);
    }
}
