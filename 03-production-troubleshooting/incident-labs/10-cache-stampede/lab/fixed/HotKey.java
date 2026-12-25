import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** BẢN ĐÃ SỬA. API trang chủ đọc một key qua cache-aside, DB phía sau có pool 20 connection. Chạy: java HotKey.java */
public class HotKey {
    static final int REQUESTS_PER_SECOND = 1000;
    static final long TTL_MS = 3000;
    static final long QUERY_MS = 400;                    // query tổng hợp trang chủ
    static final long POOL_TIMEOUT_MS = 1000;            // giống HikariCP connectionTimeout

    record Entry(String value, long expiresAt) {}

    static final Map<String, Entry> cache = new ConcurrentHashMap<>();
    static final ConcurrentMap<String, CompletableFuture<String>> inFlight = new ConcurrentHashMap<>();
    static final Semaphore connectionPool = new Semaphore(20, true);
    static final AtomicInteger queries = new AtomicInteger(), errors = new AtomicInteger(), requests = new AtomicInteger();
    static final Queue<Long> latencies = new ConcurrentLinkedQueue<>();

    static String queryDatabase() throws Exception {
        if (!connectionPool.tryAcquire(POOL_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
            throw new TimeoutException("Connection is not available, request timed out after " + POOL_TIMEOUT_MS + "ms");
        }
        try {
            queries.incrementAndGet();
            Thread.sleep(QUERY_MS);
            return "homepage";
        } finally {
            connectionPool.release();
        }
    }

    static String homepage() throws Exception {
        Entry entry = cache.get("homepage");
        if (entry != null && entry.expiresAt() > System.currentTimeMillis()) {
            return entry.value();
        }
        return reload(entry);
    }

    /** Một người tính lại, người khác dùng bản cũ (hoặc chờ nếu chưa có bản nào). */
    static String reload(Entry stale) throws Exception {
        CompletableFuture<String> mine = new CompletableFuture<>();
        CompletableFuture<String> running = inFlight.putIfAbsent("homepage", mine);
        if (running != null) {
            return stale != null ? stale.value() : running.get(POOL_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        }
        try {
            Entry latest = cache.get("homepage");         // có thể người trước vừa tính xong
            String value = latest != null && latest.expiresAt() > System.currentTimeMillis() ? latest.value() : queryDatabase();
            if (latest == null || !latest.value().equals(value) || latest.expiresAt() <= System.currentTimeMillis()) {
                long jitter = ThreadLocalRandom.current().nextLong(TTL_MS / 10);
                cache.put("homepage", new Entry(value, System.currentTimeMillis() + TTL_MS + jitter));
            }
            mine.complete(value);
            return value;
        } catch (Exception e) {
            mine.completeExceptionally(e);
            if (stale != null) return stale.value();      // DB lỗi: phục vụ bản cũ còn hơn báo lỗi
            throw e;
        } finally {
            inFlight.remove("homepage", mine);
        }
    }

    public static void main(String[] args) throws Exception {
        homepage();                                       // làm nóng cache trước khi nhận tải
        queries.set(0);
        ScheduledExecutorService report = Executors.newSingleThreadScheduledExecutor();
        long start = System.currentTimeMillis();
        report.scheduleAtFixedRate(() -> {
            List<Long> sample = new ArrayList<>();
            for (Long ms; (ms = latencies.poll()) != null; ) sample.add(ms);
            Collections.sort(sample);
            long p99 = sample.isEmpty() ? 0 : sample.get((int) (sample.size() * 0.99));
            System.out.printf("t=%2ds done=%5d errors=%4d dbQueries=%3d poolActive=%2d poolWaiting=%4d p99=%4dms%n",
                    (System.currentTimeMillis() - start) / 1000, requests.getAndSet(0), errors.getAndSet(0),
                    queries.getAndSet(0), 20 - connectionPool.availablePermits(), connectionPool.getQueueLength(), p99);
        }, 1, 1, TimeUnit.SECONDS);

        try (ExecutorService users = Executors.newVirtualThreadPerTaskExecutor()) {
            long next = System.nanoTime();
            for (int i = 0; i < REQUESTS_PER_SECOND * 11; i++) {
                users.submit(() -> {
                    long begin = System.nanoTime();
                    try { homepage(); } catch (Exception e) { errors.incrementAndGet(); }
                    latencies.add((System.nanoTime() - begin) / 1_000_000);
                    requests.incrementAndGet();
                });
                next += 1_000_000_000L / REQUESTS_PER_SECOND;
                while (System.nanoTime() < next) Thread.sleep(0, 200_000);
            }
        }
        Thread.sleep(1000);
        report.shutdownNow();
    }
}
