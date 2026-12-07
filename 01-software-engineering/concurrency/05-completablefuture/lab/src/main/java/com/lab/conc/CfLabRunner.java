package com.lab.conc;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runner executing parallel 3-service aggregation, anyOf replica race,
 * commonPool starvation, and exception-swallowing demonstrations.
 */
public final class CfLabRunner {

    private CfLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== CONC-05: CompletableFuture & Async Composition Lab ===");
        System.out.printf("CPU cores: %d | Java: %s%n%n",
                Runtime.getRuntime().availableProcessors(),
                System.getProperty("java.version"));

        AtomicInteger seq = new AtomicInteger(1);
        ExecutorService ioPool = new ThreadPoolExecutor(
                8, 16, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(32),
                r -> new Thread(r, "app-io-" + seq.getAndIncrement()),
                new ThreadPoolExecutor.CallerRunsPolicy());

        try {
            // 1. Healthy parallel 3-service fan-out (~60ms + 70ms + 50ms => ~70ms instead of 180ms!)
            ParallelOrderAggregator.OrderAggregationResult healthy =
                    ParallelOrderAggregator.aggregateOrder("ORD-101", "SKU-9", 60, 70, false, 50, 120, ioPool);
            System.out.println("[1a] Healthy parallel 3-service call (seq sum = 180ms):");
            System.out.println("  " + healthy);

            // 2. Degraded call: Pricing throws 503 -> exceptionally fallback; Fraud slow (220ms) -> completeOnTimeout @ 80ms
            ParallelOrderAggregator.OrderAggregationResult degraded =
                    ParallelOrderAggregator.aggregateOrder("ORD-102", "SKU-9", 50, 40, true, 220, 80, ioPool);
            System.out.println("[1b] Degraded call (Pricing 503 + Fraud >80ms timeout):");
            System.out.println("  " + degraded);

            // 3. anyOf fastest replica race
            String winner = ParallelOrderAggregator.raceFastestReplica(90, 20, ioPool);
            System.out.println("[1c] anyOf replica race (90ms vs 20ms) -> winner: " + winner + "\n");

            // 4. commonPool blocking IO starvation
            CommonPoolStarvationAndSwallowDemo.StarvationReport starvation =
                    CommonPoolStarvationAndSwallowDemo.measureCommonPoolStarvation(160, ioPool);
            System.out.println("[2] ForkJoinPool.commonPool() IO Starvation Test:");
            System.out.printf("  commonPool parallelism=%d | fast task on dedicated IO pool=%d ms | fast task on STARVED commonPool=%d ms (worker=%s)%n%n",
                    starvation.commonPoolParallelism(),
                    starvation.fastTaskOnDedicatedPoolMs(),
                    starvation.fastTaskOnCommonPoolMs(),
                    starvation.commonPoolThreadName());

            // 5. Exception swallowing vs recovery
            CommonPoolStarvationAndSwallowDemo.ExceptionSwallowReport exReport =
                    CommonPoolStarvationAndSwallowDemo.demonstrateExceptionHandling(ioPool);
            System.out.println("[3] Exception Handling & Silent Swallow Pitfall:");
            System.out.println("  " + exReport);
        } finally {
            ioPool.shutdown();
            ioPool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }
}
