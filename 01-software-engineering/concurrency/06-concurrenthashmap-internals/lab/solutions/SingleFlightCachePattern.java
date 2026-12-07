import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Reference solution: Never execute blocking I/O or cross-key lookups directly inside
 * ConcurrentHashMap.computeIfAbsent's bin lock. Instead, store a lightweight CompletableFuture
 * placeholder inside computeIfAbsent and release the bin lock immediately before I/O completes.
 *
 * Run standalone: java SingleFlightCachePattern.java
 */
public class SingleFlightCachePattern {

    private final ConcurrentHashMap<String, CompletableFuture<String>> cache = new ConcurrentHashMap<>();
    private final ExecutorService ioPool;
    private final AtomicInteger upstreamCalls = new AtomicInteger();

    public SingleFlightCachePattern(ExecutorService ioPool) {
        this.ioPool = ioPool;
    }

    /**
     * Only creates an incomplete CompletableFuture inside computeIfAbsent (nanoseconds, zero I/O,
     * zero recursive map calls inside bin lock), then kicks off async work safely after lock release.
     */
    public CompletableFuture<String> getOrLoadAsync(String key) {
        CompletableFuture<String> existing = cache.get(key);
        if (existing != null && !existing.isCompletedExceptionally()) {
            return existing;
        }

        CompletableFuture<String> newPromise = new CompletableFuture<>();
        CompletableFuture<String> winner = cache.putIfAbsent(key, newPromise);
        if (winner != null) {
            return winner;
        }

        CompletableFuture.supplyAsync(() -> loadFromDbOrPartner(key), ioPool)
                .whenComplete((val, ex) -> {
                    if (ex != null) {
                        cache.remove(key, newPromise); // Evict failed future so future requests can retry!
                        newPromise.completeExceptionally(ex);
                    } else {
                        newPromise.complete(val);
                    }
                });
        return newPromise;
    }

    private String loadFromDbOrPartner(String key) {
        int count = upstreamCalls.incrementAndGet();
        try {
            Thread.sleep(40);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return "value(" + key + ")#" + count;
    }

    public static void main(String[] args) {
        ExecutorService pool = Executors.newFixedThreadPool(4);
        SingleFlightCachePattern singleFlight = new SingleFlightCachePattern(pool);
        try {
            var calls = java.util.stream.IntStream.range(0, 12)
                    .mapToObj(i -> singleFlight.getOrLoadAsync("RATE-USD"))
                    .toList();
            CompletableFuture.allOf(calls.toArray(CompletableFuture[]::new)).join();
            System.out.println("Resolved value: " + calls.get(0).join()
                    + " | Concurrent callers=12 | Upstream DB calls executed=" + singleFlight.upstreamCalls.get());
        } finally {
            pool.shutdownNow();
        }
    }
}
