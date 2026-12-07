package com.lab.conc;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Runner executing read-heavy lock benchmarks, fair vs non-fair throughput tax,
 * tryLock timeout avoidance, and DualConditionBoundedQueue verification.
 */
public final class LocksLabRunner {

    private LocksLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== CONC-07: ReentrantLock, ReadWriteLock & StampedLock Lab ===");
        System.out.printf("CPU cores: %d | Java: %s%n%n",
                Runtime.getRuntime().availableProcessors(),
                System.getProperty("java.version"));

        System.out.println("[1] Read-heavy workload (11 readers x 300,000 reads + 1 writer x 20,000 writes):");
        for (ReadHeavyCacheBenchmark.BenchmarkRow row :
                ReadHeavyCacheBenchmark.benchmarkReadHeavy(11, 300_000, 1, 20_000)) {
            System.out.printf("  %-26s | %,10d reads | %4d ms | %s%n",
                    row.implementation(), row.totalReads(), row.elapsedMs(), row.note());
        }
        System.out.println();

        System.out.println("[2] Read-only workload (12 readers x 400,000 reads, 0 writers):");
        for (ReadHeavyCacheBenchmark.BenchmarkRow row :
                ReadHeavyCacheBenchmark.benchmarkReadHeavy(12, 400_000, 0, 0)) {
            System.out.printf("  %-26s | %,10d reads | %4d ms | %s%n",
                    row.implementation(), row.totalReads(), row.elapsedMs(), row.note());
        }
        System.out.println();

        ReadHeavyCacheBenchmark.FairnessResult fairness =
                ReadHeavyCacheBenchmark.compareFairVsNonFairLock(8, 25_000);
        System.out.printf("[3] Fairness Tax (8 threads x 25,000 lock/unlock cycles): nonFair=%d ms | fair(FIFO)=%d ms%n%n",
                fairness.nonFairMs(), fairness.fairMs());

        ReentrantLock contended = new ReentrantLock();
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread holder = new Thread(() -> {
            contended.lock();
            try {
                locked.countDown();
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                contended.unlock();
            }
        });
        holder.start();
        locked.await();
        boolean acquired = contended.tryLock(30, TimeUnit.MILLISECONDS);
        release.countDown();
        holder.join();
        System.out.println("[4] tryLock(30ms) while lock held by another thread -> acquired=" + acquired);

        ReadHeavyCacheBenchmark.StampedOptimisticCache slCheck = new ReadHeavyCacheBenchmark.StampedOptimisticCache();
        System.out.println("[5] StampedLock non-reentrant write verify (tryWriteLock inside writeLock returns 0): "
                + slCheck.isNonReentrantWriteVerified());
    }
}
