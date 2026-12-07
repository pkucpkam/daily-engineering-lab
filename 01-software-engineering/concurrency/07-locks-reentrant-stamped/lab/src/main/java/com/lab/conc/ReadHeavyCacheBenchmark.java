package com.lab.conc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.concurrent.locks.StampedLock;

/**
 * Compares read-heavy cache throughput across synchronized, ReentrantLock,
 * ReentrantReadWriteLock, and StampedLock optimistic read; plus fairness & Condition demos.
 */
public final class ReadHeavyCacheBenchmark {

    private ReadHeavyCacheBenchmark() {
    }

    public interface CoordinateCache {
        void updateSameValues(long v);

        long readAndVerifyEqual();
    }

    public static final class SynchronizedCache implements CoordinateCache {
        private long a;
        private long b;

        @Override
        public synchronized void updateSameValues(long v) {
            this.a = v;
            this.b = v;
        }

        @Override
        public synchronized long readAndVerifyEqual() {
            if (a != b) {
                throw new AssertionError("Torn read in SynchronizedCache: " + a + " != " + b);
            }
            return a;
        }
    }

    public static final class ReadWriteCache implements CoordinateCache {
        private final ReentrantReadWriteLock rwl = new ReentrantReadWriteLock();
        private final Lock rLock = rwl.readLock();
        private final Lock wLock = rwl.writeLock();
        private long a;
        private long b;

        @Override
        public void updateSameValues(long v) {
            wLock.lock();
            try {
                this.a = v;
                this.b = v;
            } finally {
                wLock.unlock();
            }
        }

        @Override
        public long readAndVerifyEqual() {
            rLock.lock();
            try {
                if (a != b) {
                    throw new AssertionError("Torn read in ReadWriteCache: " + a + " != " + b);
                }
                return a;
            } finally {
                rLock.unlock();
            }
        }
    }

    public static final class StampedOptimisticCache implements CoordinateCache {
        private final StampedLock sl = new StampedLock();
        private final LongAdder optimisticHits = new LongAdder();
        private final LongAdder fallbackReadLocks = new LongAdder();
        private long a;
        private long b;

        @Override
        public void updateSameValues(long v) {
            long stamp = sl.writeLock();
            try {
                this.a = v;
                this.b = v;
            } finally {
                sl.unlockWrite(stamp);
            }
        }

        @Override
        public long readAndVerifyEqual() {
            long stamp = sl.tryOptimisticRead();
            long curA = this.a;
            long curB = this.b;
            if (!sl.validate(stamp)) {
                fallbackReadLocks.increment();
                stamp = sl.readLock();
                try {
                    curA = this.a;
                    curB = this.b;
                } finally {
                    sl.unlockRead(stamp);
                }
            } else {
                optimisticHits.increment();
            }
            if (curA != curB) {
                throw new AssertionError("Torn read after validation in StampedCache: " + curA + " != " + curB);
            }
            return curA;
        }

        public long optimisticHits() {
            return optimisticHits.sum();
        }

        public long fallbackReadLocks() {
            return fallbackReadLocks.sum();
        }

        public boolean isNonReentrantWriteVerified() {
            long first = sl.writeLock();
            try {
                return sl.tryWriteLock() == 0L; // Zero means lock could NOT be re-acquired by same thread!
            } finally {
                sl.unlockWrite(first);
            }
        }
    }

    public record BenchmarkRow(
            String implementation,
            int readerThreads,
            int writerThreads,
            long totalReads,
            long elapsedMs,
            String note) {
    }

    public static List<BenchmarkRow> benchmarkReadHeavy(int readers, int readsPerReader, int writers, int writesPerWriter)
            throws InterruptedException {
        List<BenchmarkRow> rows = new ArrayList<>();
        rows.add(measure("synchronized", new SynchronizedCache(), readers, readsPerReader, writers, writesPerWriter));
        rows.add(measure("ReentrantReadWriteLock", new ReadWriteCache(), readers, readsPerReader, writers, writesPerWriter));
        StampedOptimisticCache stamped = new StampedOptimisticCache();
        BenchmarkRow stampedRow = measure("StampedLock (optimistic)", stamped, readers, readsPerReader, writers, writesPerWriter);
        rows.add(new BenchmarkRow(
                stampedRow.implementation(),
                stampedRow.readerThreads(),
                stampedRow.writerThreads(),
                stampedRow.totalReads(),
                stampedRow.elapsedMs(),
                String.format("optimisticHits=%,d, fallbacks=%,d", stamped.optimisticHits(), stamped.fallbackReadLocks())));
        return rows;
    }

    private static BenchmarkRow measure(
            String name,
            CoordinateCache cache,
            int readers,
            int readsPerReader,
            int writers,
            int writesPerWriter) throws InterruptedException {
        CountDownLatch gate = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(readers + writers);
        LongAdder sink = new LongAdder();

        for (int r = 0; r < readers; r++) {
            new Thread(() -> {
                awaitQuietly(gate);
                long sum = 0;
                for (int i = 0; i < readsPerReader; i++) {
                    sum += cache.readAndVerifyEqual();
                }
                sink.add(sum);
                done.countDown();
            }, "reader-" + r).start();
        }

        for (int w = 0; w < writers; w++) {
            new Thread(() -> {
                awaitQuietly(gate);
                for (int i = 1; i <= writesPerWriter; i++) {
                    cache.updateSameValues(i);
                }
                done.countDown();
            }, "writer-" + w).start();
        }

        long start = System.nanoTime();
        gate.countDown();
        done.await();
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        return new BenchmarkRow(name, readers, writers, (long) readers * readsPerReader, elapsedMs, "checksum=" + sink.sum());
    }

    public record FairnessResult(long nonFairMs, long fairMs) {
    }

    public static FairnessResult compareFairVsNonFairLock(int threads, int iterationsPerThread)
            throws InterruptedException {
        long nonFairMs = runContendedCounter(new ReentrantLock(false), threads, iterationsPerThread);
        long fairMs = runContendedCounter(new ReentrantLock(true), threads, iterationsPerThread);
        return new FairnessResult(nonFairMs, fairMs);
    }

    private static long runContendedCounter(ReentrantLock lock, int threads, int iterations) throws InterruptedException {
        CountDownLatch gate = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        final long[] counter = {0};

        for (int i = 0; i < threads; i++) {
            new Thread(() -> {
                awaitQuietly(gate);
                for (int j = 0; j < iterations; j++) {
                    lock.lock();
                    try {
                        counter[0]++;
                    } finally {
                        lock.unlock();
                    }
                }
                done.countDown();
            }).start();
        }
        long start = System.nanoTime();
        gate.countDown();
        done.await();
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }

    /**
     * Bounded queue separating notFull and notEmpty Condition queues (impossible with single monitor wait/notify).
     */
    public static final class DualConditionBoundedQueue<T> {
        private final ReentrantLock lock = new ReentrantLock();
        private final Condition notFull = lock.newCondition();
        private final Condition notEmpty = lock.newCondition();
        private final Deque<T> items = new ArrayDeque<>();
        private final int capacity;

        public DualConditionBoundedQueue(int capacity) {
            this.capacity = capacity;
        }

        public void put(T item) throws InterruptedException {
            lock.lock();
            try {
                while (items.size() == capacity) {
                    notFull.await();
                }
                items.addLast(item);
                notEmpty.signal();
            } finally {
                lock.unlock();
            }
        }

        public T take() throws InterruptedException {
            lock.lock();
            try {
                while (items.isEmpty()) {
                    notEmpty.await();
                }
                T item = items.removeFirst();
                notFull.signal();
                return item;
            } finally {
                lock.unlock();
            }
        }

        public boolean tryOfferWithin(T item, long timeout, TimeUnit unit) throws InterruptedException {
            if (!lock.tryLock(timeout, unit)) {
                return false;
            }
            try {
                if (items.size() == capacity) {
                    return false;
                }
                items.addLast(item);
                notEmpty.signal();
                return true;
            } finally {
                lock.unlock();
            }
        }
    }

    private static void awaitQuietly(CountDownLatch gate) {
        try {
            gate.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
