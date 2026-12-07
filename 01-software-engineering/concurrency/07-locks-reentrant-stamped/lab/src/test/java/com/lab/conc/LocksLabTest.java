package com.lab.conc;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import static org.assertj.core.api.Assertions.assertThat;

class LocksLabTest {

    @Test
    void stampedOptimisticCacheNeverObservesTornReadUnderConcurrentWrites() throws InterruptedException {
        var rows = ReadHeavyCacheBenchmark.benchmarkReadHeavy(6, 50_000, 1, 5_000);
        assertThat(rows).hasSize(3);
    }

    @Test
    void stampedLockWriteLockIsNotReentrant() {
        var cache = new ReadHeavyCacheBenchmark.StampedOptimisticCache();
        assertThat(cache.isNonReentrantWriteVerified()).isTrue();
    }

    @Test
    void tryLockWithTimeoutReturnsFalseCleanlyWithoutBlockingForever() throws InterruptedException {
        ReentrantLock lock = new ReentrantLock();
        CountDownLatch acquired = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        Thread holder = new Thread(() -> {
            lock.lock();
            try {
                acquired.countDown();
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                lock.unlock();
            }
        });
        holder.start();
        acquired.await();

        try {
            assertThat(lock.tryLock(25, TimeUnit.MILLISECONDS)).isFalse();
        } finally {
            release.countDown();
            holder.join();
        }
    }

    @Test
    void dualConditionBoundedQueueExchangesAllItemsBetweenProducerAndConsumer() throws InterruptedException {
        var queue = new ReadHeavyCacheBenchmark.DualConditionBoundedQueue<Integer>(3);
        int count = 500;

        Thread producer = new Thread(() -> {
            try {
                for (int i = 1; i <= count; i++) {
                    queue.put(i);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        final long[] sum = {0};
        Thread consumer = new Thread(() -> {
            try {
                for (int i = 1; i <= count; i++) {
                    sum[0] += queue.take();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        producer.start();
        consumer.start();
        producer.join();
        consumer.join();

        assertThat(sum[0]).isEqualTo((long) count * (count + 1) / 2);
    }
}
