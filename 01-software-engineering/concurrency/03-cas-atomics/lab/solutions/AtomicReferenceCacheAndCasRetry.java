import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Reference solution illustrating immutable CAS snapshot swaps with AtomicReference
 * and why updateAndGet lambdas must remain pure (side-effect free) due to CAS retries.
 *
 * Run standalone: java AtomicReferenceCacheAndCasRetry.java
 */
public class AtomicReferenceCacheAndCasRetry {

    public record RateTableSnapshot(long version, int baseFeeBps, List<String> activeGateways) {
        public RateTableSnapshot {
            activeGateways = List.copyOf(activeGateways);
        }
    }

    private final AtomicReference<RateTableSnapshot> currentTable =
            new AtomicReference<>(new RateTableSnapshot(1, 150, List.of("NAPAS", "VISA")));

    /**
     * Pure CAS transition via updateAndGet: safe under contention because lambda computes
     * an immutable object from 'prev' without touching shared state or I/O.
     */
    public RateTableSnapshot addGatewaySafely(String gatewayCode, AtomicInteger invocationCounter) {
        return currentTable.updateAndGet(prev -> {
            invocationCounter.incrementAndGet(); // Only for instrumentation in this demo
            if (prev.activeGateways().contains(gatewayCode)) {
                return prev;
            }
            var updated = new java.util.ArrayList<>(prev.activeGateways());
            updated.add(gatewayCode);
            return new RateTableSnapshot(prev.version() + 1, prev.baseFeeBps(), updated);
        });
    }

    public RateTableSnapshot snapshot() {
        return currentTable.get();
    }

    public static void main(String[] args) throws InterruptedException {
        AtomicReferenceCacheAndCasRetry registry = new AtomicReferenceCacheAndCasRetry();
        AtomicInteger lambdaExecutions = new AtomicInteger();
        int threads = 8;
        CountDownLatch gate = new CountDownLatch(1);
        List<Thread> workers = new java.util.ArrayList<>(threads);
        List<String> added = new CopyOnWriteArrayList<>();

        for (int i = 0; i < threads; i++) {
            String gw = "GW-" + i;
            Thread t = new Thread(() -> {
                try {
                    gate.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                RateTableSnapshot after = registry.addGatewaySafely(gw, lambdaExecutions);
                added.add(gw + "@v" + after.version());
            });
            workers.add(t);
            t.start();
        }

        gate.countDown();
        for (Thread t : workers) {
            t.join();
        }

        RateTableSnapshot finalSnapshot = registry.snapshot();
        System.out.println("Final snapshot: " + finalSnapshot);
        System.out.println("Worker completions: " + added.size()
                + " | Lambda total invocations (including CAS retries): " + lambdaExecutions.get());
    }
}
