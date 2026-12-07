package com.lab.conc;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Demonstrates two classic CompletableFuture production failures:
 * 1. Blocking IO on default ForkJoinPool.commonPool() starving unrelated JVM-wide tasks.
 * 2. Silent exception swallowing in unjoined/unhandled async pipelines.
 */
public final class CommonPoolStarvationAndSwallowDemo {

    private CommonPoolStarvationAndSwallowDemo() {
    }

    public record StarvationReport(
            int commonPoolParallelism,
            long fastTaskOnCommonPoolMs,
            long fastTaskOnDedicatedPoolMs,
            String commonPoolThreadName) {
    }

    public record ExceptionSwallowReport(
            boolean fireAndForgetReachedUncaughtHandler,
            boolean fireAndForgetCompletedExceptionally,
            boolean whenCompletePreservedException,
            String exceptionallyFallbackValue) {
    }

    /**
     * Saturates ForkJoinPool.commonPool() with blocking sleep tasks and times how long
     * an unrelated trivial computation takes when placed on commonPool vs a dedicated executor.
     */
    public static StarvationReport measureCommonPoolStarvation(
            long blockingIoDurationMs,
            Executor dedicatedFastPool) throws InterruptedException {

        int parallelism = ForkJoinPool.commonPool().getParallelism();
        int saturatingCount = Math.max(parallelism, 4);
        CountDownLatch allBlocked = new CountDownLatch(saturatingCount);
        List<CompletableFuture<Void>> ioBlockers = new ArrayList<>(saturatingCount);

        for (int i = 0; i < saturatingCount; i++) {
            ioBlockers.add(CompletableFuture.runAsync(() -> {
                allBlocked.countDown();
                try {
                    Thread.sleep(blockingIoDurationMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        // Wait until all commonPool workers have started sleeping
        allBlocked.await(1, TimeUnit.SECONDS);

        long startDedicated = System.nanoTime();
        CompletableFuture<String> dedicatedFuture = CompletableFuture.supplyAsync(
                () -> "fast-on-" + Thread.currentThread().getName(),
                dedicatedFastPool);
        dedicatedFuture.join();
        long dedicatedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startDedicated);

        final String[] commonWorkerName = new String[1];
        long startCommon = System.nanoTime();
        CompletableFuture<String> commonFastFuture = CompletableFuture.supplyAsync(() -> {
            commonWorkerName[0] = Thread.currentThread().getName();
            return commonWorkerName[0];
        });
        commonFastFuture.join();
        long commonMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startCommon);

        CompletableFuture.allOf(ioBlockers.toArray(CompletableFuture[]::new)).join();

        return new StarvationReport(parallelism, commonMs, dedicatedMs, commonWorkerName[0]);
    }

    /**
     * Compares:
     * - Fire-and-forget failing supplyAsync without .join()/.exceptionally() (swallowed!)
     * - whenComplete() observing failure WITHOUT absorbing it
     * - exceptionally() catching and returning fallback value
     */
    public static ExceptionSwallowReport demonstrateExceptionHandling(Executor ioPool) {
        AtomicBoolean globalHandlerInvoked = new AtomicBoolean(false);
        Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> globalHandlerInvoked.set(true));

        try {
            // Case 1: Fire-and-forget -> failure stored inside CF, never reaches UncaughtExceptionHandler!
            CompletableFuture<String> fireAndForget = CompletableFuture.supplyAsync(() -> {
                throw new IllegalStateException("boom-swallowed");
            }, ioPool);
            // Wait until task itself completes, intentionally NOT calling .join() or .exceptionally()
            while (!fireAndForget.isDone()) {
                Thread.onSpinWait();
            }

            // Case 2: whenComplete observes exception but still propagates CompletionException on join()
            CompletableFuture<String> observedOnly = CompletableFuture.<String>supplyAsync(() -> {
                        throw new IllegalArgumentException("bad-input");
                    }, ioPool)
                    .whenComplete((res, ex) -> {
                        // Telemetry/logging hook only; does NOT clear exception
                    });
            boolean preserved = false;
            try {
                observedOnly.join();
            } catch (CompletionException ex) {
                preserved = ex.getCause() instanceof IllegalArgumentException;
            }

            // Case 3: exceptionally recovers cleanly into fallback string
            String recovered = CompletableFuture.<String>supplyAsync(() -> {
                        throw new IllegalStateException("downstream-down");
                    }, ioPool)
                    .exceptionally(ex -> "fallback:" + ex.getCause().getMessage())
                    .join();

            return new ExceptionSwallowReport(
                    globalHandlerInvoked.get(),
                    fireAndForget.isCompletedExceptionally(),
                    preserved,
                    recovered);
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous);
        }
    }
}
