package com.lab.conc;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * Orchestrates 3 simulated downstream services in parallel with dedicated executor,
 * thenApply/thenCompose/thenCombine composition, completeOnTimeout fallbacks, and allOf/anyOf.
 */
public final class ParallelOrderAggregator {

    private ParallelOrderAggregator() {
    }

    public record InventoryQuote(boolean inStock, String warehouseId) {
    }

    public record PricingQuote(int unitPriceUsd, String source) {
    }

    public record FraudDecision(String riskLevel, boolean fromFallback) {
    }

    public record OrderAggregationResult(
            String orderId,
            InventoryQuote inventory,
            PricingQuote pricing,
            FraudDecision fraud,
            long wallClockMs,
            String composingThread) {
    }

    public static CompletableFuture<InventoryQuote> checkAndReserveAsync(
            String sku, long lookupDelayMs, long reserveDelayMs, Executor ioPool) {
        return CompletableFuture.supplyAsync(() -> {
                    sleepQuietly(lookupDelayMs);
                    return new InventoryQuote(true, "VN-HCM-01");
                }, ioPool)
                // Dependent async step: use thenCompose to flatten CompletableFuture<CompletableFuture<T>>
                .thenCompose(initial -> CompletableFuture.supplyAsync(() -> {
                    sleepQuietly(reserveDelayMs);
                    return new InventoryQuote(initial.inStock(), initial.warehouseId() + ":RESERVED");
                }, ioPool));
    }

    public static CompletableFuture<PricingQuote> fetchPricingAsync(
            String sku, long delayMs, boolean simulateFailure, Executor ioPool) {
        return CompletableFuture.supplyAsync(() -> {
                    sleepQuietly(delayMs);
                    if (simulateFailure) {
                        throw new IllegalStateException("Pricing upstream HTTP 503");
                    }
                    return 240;
                }, ioPool)
                // Synchronous pure transform via thenApply (no extra thread hop needed)
                .thenApply(price -> new PricingQuote(price, "live-pricing"))
                .exceptionally(ex -> new PricingQuote(250, "cached-fallback:" + ex.getCause().getMessage()));
    }

    public static CompletableFuture<FraudDecision> evaluateFraudWithTimeoutAsync(
            String orderId, long serviceDelayMs, long timeoutMs, Executor ioPool) {
        return CompletableFuture.supplyAsync(() -> {
                    sleepQuietly(serviceDelayMs);
                    return new FraudDecision("LOW_RISK", false);
                }, ioPool)
                .completeOnTimeout(new FraudDecision("REVIEW_FALLBACK", true), timeoutMs, TimeUnit.MILLISECONDS);
    }

    /**
     * Fans out to 3 independent service calls, uses thenCombine on inventory+pricing,
     * awaits allOf, and returns structured result.
     */
    public static OrderAggregationResult aggregateOrder(
            String orderId,
            String sku,
            long inventoryDelayMs,
            long pricingDelayMs,
            boolean pricingFail,
            long fraudDelayMs,
            long fraudTimeoutMs,
            Executor ioPool) {

        long startNs = System.nanoTime();

        CompletableFuture<InventoryQuote> inventoryCf =
                checkAndReserveAsync(sku, inventoryDelayMs / 2, inventoryDelayMs - inventoryDelayMs / 2, ioPool);
        CompletableFuture<PricingQuote> pricingCf =
                fetchPricingAsync(sku, pricingDelayMs, pricingFail, ioPool);
        CompletableFuture<FraudDecision> fraudCf =
                evaluateFraudWithTimeoutAsync(orderId, fraudDelayMs, fraudTimeoutMs, ioPool);

        CompletableFuture<String> summaryPair = inventoryCf.thenCombine(pricingCf,
                (inv, price) -> inv.warehouseId() + "/" + price.source());

        CompletableFuture<Void> all = CompletableFuture.allOf(summaryPair, fraudCf);
        all.join();

        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs);
        return new OrderAggregationResult(
                orderId,
                inventoryCf.join(),
                pricingCf.join(),
                fraudCf.join(),
                elapsedMs,
                Thread.currentThread().getName());
    }

    /**
     * Races two replica endpoints via CompletableFuture.anyOf and returns fastest result.
     */
    public static String raceFastestReplica(long primaryDelayMs, long secondaryDelayMs, Executor ioPool) {
        CompletableFuture<String> primary = CompletableFuture.supplyAsync(() -> {
            sleepQuietly(primaryDelayMs);
            return "replica-sg";
        }, ioPool);
        CompletableFuture<String> secondary = CompletableFuture.supplyAsync(() -> {
            sleepQuietly(secondaryDelayMs);
            return "replica-vn";
        }, ioPool);

        CompletableFuture<Object> fastest = CompletableFuture.anyOf(primary, secondary);
        return (String) fastest.join();
    }

    private static void sleepQuietly(long ms) {
        if (ms <= 0) {
            return;
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
