import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Reference solution implementing canonical Lock Ordering (with identityHashCode tie-breaker)
 * and bounded tryLock + random jitter backoff for deadlock/livelock-free transfers.
 *
 * Run standalone: java BankTransferOrderedAndTimed.java
 */
public class BankTransferOrderedAndTimed {

    private static final Object TIE_LOCK = new Object();

    public static final class SafeAccount {
        final long id;
        final ReentrantLock lock = new ReentrantLock();
        long balance;

        public SafeAccount(long id, long balance) {
            this.id = id;
            this.balance = balance;
        }
    }

    public static void transferOrdered(SafeAccount from, SafeAccount to, long amount) {
        if (from == to) {
            return;
        }
        SafeAccount first = from;
        SafeAccount second = to;
        boolean needTieLock = false;

        int cmp = Long.compare(from.id, to.id);
        if (cmp > 0) {
            first = to;
            second = from;
        } else if (cmp == 0) {
            int hFrom = System.identityHashCode(from);
            int hTo = System.identityHashCode(to);
            if (hFrom > hTo) {
                first = to;
                second = from;
            } else if (hFrom == hTo) {
                needTieLock = true;
            }
        }

        if (needTieLock) {
            synchronized (TIE_LOCK) {
                executeMoveSynchronized(first, second, from, to, amount);
            }
        } else {
            executeMoveSynchronized(first, second, from, to, amount);
        }
    }

    private static void executeMoveSynchronized(
            SafeAccount first, SafeAccount second, SafeAccount from, SafeAccount to, long amount) {
        synchronized (first) {
            synchronized (second) {
                from.balance -= amount;
                to.balance += amount;
            }
        }
    }

    public static boolean transferTimedWithJitter(SafeAccount from, SafeAccount to, long amount, long budgetMs)
            throws InterruptedException {
        if (from == to) {
            return true;
        }
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(budgetMs);
        while (System.nanoTime() < deadline) {
            if (from.lock.tryLock()) {
                try {
                    if (to.lock.tryLock()) {
                        try {
                            from.balance -= amount;
                            to.balance += amount;
                            return true;
                        } finally {
                            to.lock.unlock();
                        }
                    }
                } finally {
                    from.lock.unlock();
                }
            }
            Thread.sleep(ThreadLocalRandom.current().nextInt(1, 6));
        }
        return false;
    }

    public static void main(String[] args) throws InterruptedException {
        SafeAccount a = new SafeAccount(1L, 10_000);
        SafeAccount b = new SafeAccount(2L, 10_000);
        transferOrdered(a, b, 1_500);
        boolean timedOk = transferTimedWithJitter(b, a, 500, 100);
        System.out.println("Ordered + Timed Jitter result: A=" + a.balance + ", B=" + b.balance
                + ", sum=" + (a.balance + b.balance) + ", timedOk=" + timedOk);
    }
}
