package com.lab.conc;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Reproduces A <-> B money-transfer deadlock, lockstep livelock vs jitter fix,
 * starvation comparison, and canonical lock ordering fix.
 */
public final class AccountTransferAndHazards {

    private static final Object TIE_BREAKER_LOCK = new Object();

    private AccountTransferAndHazards() {
    }

    public static final class Account {
        private final long id;
        private long balance;
        private final ReentrantLock lock = new ReentrantLock();

        public Account(long id, long balance) {
            this.id = id;
            this.balance = balance;
        }

        public long id() {
            return id;
        }

        public long balance() {
            return balance;
        }

        public ReentrantLock lock() {
            return lock;
        }

        public void debit(long amount) {
            this.balance -= amount;
        }

        public void credit(long amount) {
            this.balance += amount;
        }
    }

    /**
     * Breaks Circular Wait (Coffman #4) by acquiring locks strictly in ascending total order:
     * first compare entity id, then System.identityHashCode, then fallback global TIE_BREAKER_LOCK.
     */
    public static void transferSafeLockOrdering(Account from, Account to, long amount) {
        if (from == to) {
            return;
        }
        int cmp = Long.compare(from.id(), to.id());
        if (cmp < 0) {
            synchronized (from) {
                synchronized (to) {
                    move(from, to, amount);
                }
            }
        } else if (cmp > 0) {
            synchronized (to) {
                synchronized (from) {
                    move(from, to, amount);
                }
            }
        } else {
            int hFrom = System.identityHashCode(from);
            int hTo = System.identityHashCode(to);
            if (hFrom < hTo) {
                synchronized (from) {
                    synchronized (to) {
                        move(from, to, amount);
                    }
                }
            } else if (hFrom > hTo) {
                synchronized (to) {
                    synchronized (from) {
                        move(from, to, amount);
                    }
                }
            } else {
                synchronized (TIE_BREAKER_LOCK) {
                    synchronized (from) {
                        synchronized (to) {
                            move(from, to, amount);
                        }
                    }
                }
            }
        }
    }

    private static void move(Account from, Account to, long amount) {
        from.debit(amount);
        to.credit(amount);
    }

    /**
     * Breaks Hold & Wait / No Preemption using ReentrantLock.tryLock(timeout) + random jitter backoff.
     */
    public static boolean transferWithTryLockJitter(Account from, Account to, long amount, long maxWaitMs)
            throws InterruptedException {
        if (from == to) {
            return true;
        }
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(maxWaitMs);
        while (System.nanoTime() < deadline) {
            if (from.lock().tryLock()) {
                try {
                    if (to.lock().tryLock()) {
                        try {
                            move(from, to, amount);
                            return true;
                        } finally {
                            to.lock().unlock();
                        }
                    }
                } finally {
                    from.lock().unlock();
                }
            }
            // Randomized backoff breaks symmetric collision timing!
            Thread.sleep(ThreadLocalRandom.current().nextInt(1, 5));
        }
        return false;
    }

    public record LivelockOutcome(int completedTransfers, int failedCollisions, long[] deadlockedThreadIds) {
    }

    /**
     * Demonstrates symmetric Livelock: both threads lock their first lock at exact same barrier phase,
     * tryLock the second lock simultaneously -> fail -> politely release and retry in lockstep!
     * Note: Threads remain active/RUNNABLE and ThreadMXBean reports NULL deadlocked threads!
     */
    public static LivelockOutcome simulateLockstepLivelock(int maxRounds) throws InterruptedException {
        ReentrantLock lockA = new ReentrantLock();
        ReentrantLock lockB = new ReentrantLock();
        CyclicBarrier heldFirstBarrier = new CyclicBarrier(2);
        CyclicBarrier checkedSecondBarrier = new CyclicBarrier(2);
        AtomicInteger collisions = new AtomicInteger();
        AtomicInteger successes = new AtomicInteger();

        Thread t1 = new Thread(() -> runSymmetricStep(
                lockA, lockB, heldFirstBarrier, checkedSecondBarrier, maxRounds, collisions, successes), "livelock-1");
        Thread t2 = new Thread(() -> runSymmetricStep(
                lockB, lockA, heldFirstBarrier, checkedSecondBarrier, maxRounds, collisions, successes), "livelock-2");

        t1.start();
        t2.start();
        t1.join();
        t2.join();

        long[] deadlocked = ManagementFactory.getThreadMXBean().findDeadlockedThreads();
        return new LivelockOutcome(successes.get(), collisions.get(), deadlocked);
    }

    private static void runSymmetricStep(
            ReentrantLock first,
            ReentrantLock second,
            CyclicBarrier heldFirstBarrier,
            CyclicBarrier checkedSecondBarrier,
            int maxRounds,
            AtomicInteger collisions,
            AtomicInteger successes) {
        try {
            for (int r = 0; r < maxRounds; r++) {
                first.lock();
                boolean acquiredSecond = false;
                try {
                    // Wait until BOTH threads hold their first lock before either tries the second lock
                    heldFirstBarrier.await(2, TimeUnit.SECONDS);
                    acquiredSecond = second.tryLock();
                    if (acquiredSecond) {
                        successes.incrementAndGet();
                    } else {
                        collisions.incrementAndGet();
                    }
                    // Keep holding first lock until BOTH complete tryLock(), preventing early unlock/return strand
                    checkedSecondBarrier.await(2, TimeUnit.SECONDS);
                } finally {
                    if (acquiredSecond) {
                        second.unlock();
                    }
                    first.unlock();
                }
            }
        } catch (Exception e) {
            Thread.currentThread().interrupt();
        }
    }

    public record StarvationOutcome(long nonFairWaiterAcquisitions, long fairWaiterAcquisitions) {
    }

    /**
     * Demonstrates how a greedy thread continuously holding a non-fair lock with tiny release gaps
     * starves another thread, whereas ReentrantLock(true) guarantees FIFO turn sharing.
     */
    public static StarvationOutcome compareFairnessStarvation(long durationMs) throws InterruptedException {
        long nonFairCount = measureWaiterTurns(new ReentrantLock(false), durationMs);
        long fairCount = measureWaiterTurns(new ReentrantLock(true), durationMs);
        return new StarvationOutcome(nonFairCount, fairCount);
    }

    private static long measureWaiterTurns(ReentrantLock lock, long durationMs) throws InterruptedException {
        AtomicInteger waiterTurns = new AtomicInteger();
        CountDownLatch started = new CountDownLatch(1);
        final boolean[] stop = {false};

        Thread greedy = new Thread(() -> {
            started.countDown();
            while (!stop[0]) {
                lock.lock();
                try {
                    // Tiny hold; immediately re-enters loop without waiting if non-fair
                    Thread.onSpinWait();
                } finally {
                    lock.unlock();
                }
            }
        }, "greedy-worker");

        Thread waiter = new Thread(() -> {
            try {
                started.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            while (!stop[0]) {
                lock.lock();
                try {
                    waiterTurns.incrementAndGet();
                } finally {
                    lock.unlock();
                }
            }
        }, "starvation-victim");

        greedy.start();
        waiter.start();
        Thread.sleep(durationMs);
        stop[0] = true;
        greedy.join();
        waiter.join();
        return waiterTurns.get();
    }

    /**
     * Invoked inside an isolated forked JVM ONLY: creates classic A <-> B deadlock and holds
     * forever until caller captures jstack/Thread.print and destroys child process.
     */
    public static void triggerInfiniteDeadlockForDumpProbe() throws InterruptedException {
        Account a = new Account(1, 10_000);
        Account b = new Account(2, 10_000);
        CountDownLatch firstLocksTaken = new CountDownLatch(2);

        new Thread(() -> {
            synchronized (a) {
                firstLocksTaken.countDown();
                awaitQuietly(firstLocksTaken);
                synchronized (b) {
                    a.debit(100);
                    b.credit(100);
                }
            }
        }, "transfer-A-to-B").start();

        new Thread(() -> {
            synchronized (b) {
                firstLocksTaken.countDown();
                awaitQuietly(firstLocksTaken);
                synchronized (a) {
                    b.debit(100);
                    a.credit(100);
                }
            }
        }, "transfer-B-to-A").start();

        firstLocksTaken.await();
        ThreadMXBean mx = ManagementFactory.getThreadMXBean();
        while (mx.findDeadlockedThreads() == null) {
            Thread.sleep(10);
        }
        System.out.println("CHILD_READY_PID=" + ProcessHandle.current().pid());
        System.out.flush();
        Thread.sleep(15_000);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
