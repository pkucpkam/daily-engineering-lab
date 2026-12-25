package lab.architecture.caching;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongConsumer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.redis.core.StringRedisTemplate;

/** Đo closed-loop: 16 thread, key theo phân phối Zipf (ít sản phẩm nóng, nhiều sản phẩm nguội). */
public final class HitRateBenchmark {
    private static final int THREADS = 16;
    private static final int PRODUCTS = 1000;
    private static final Duration WARMUP = Duration.ofSeconds(2);
    private static final Duration MEASURE = Duration.ofSeconds(5);

    private final ProductRepository repository;
    private final ProductCache cache;
    private final ProductService service;
    private final StringRedisTemplate redis;
    private final double[] zipfCdf = zipfCdf(PRODUCTS);

    private HitRateBenchmark(ConfigurableApplicationContext context) {
        repository = context.getBean(ProductRepository.class);
        cache = context.getBean(ProductCache.class);
        service = context.getBean(ProductService.class);
        redis = context.getBean(StringRedisTemplate.class);
    }

    public static void main(String[] args) throws Exception {
        try (ConfigurableApplicationContext context = LabContext.start()) {
            new HitRateBenchmark(context).runAll();
        }
    }

    private void runAll() throws Exception {
        System.out.printf("%-28s %10s %9s %9s %9s %10s%n", "scenario", "req/s", "p50 ms", "p99 ms", "hit-rate", "DB read/s");
        run("no cache", 0, id -> repository.find(id));
        run("cache-aside, TTL 60s", 0, service::find);
        run("cache-aside, TTL 1s", 0, id -> readWithTtl(id, Duration.ofSeconds(1)));
        run("cache-aside, TTL 100ms", 0, id -> readWithTtl(id, Duration.ofMillis(100)));
        run("TTL 60s, 1% write", 0.01, service::find);
        run("TTL 60s, 20% write", 0.20, service::find);
    }

    private void readWithTtl(long id, Duration ttl) {
        if (cache.get(id).isEmpty()) {
            repository.find(id).ifPresent(product -> cache.put(product, ttl));
        }
    }

    private void run(String name, double writeRatio, LongConsumer read) throws Exception {
        redis.delete(redis.keys("product:*")); // KEYS chỉ chấp nhận được vì đây là Redis của lab
        load(writeRatio, read, WARMUP);
        CacheStats statsBefore = cache.stats();
        long readsBefore = repository.readCount();
        long[] latencies = load(writeRatio, read, MEASURE);
        CacheStats stats = cache.stats().minus(statsBefore);
        double seconds = MEASURE.toMillis() / 1000.0;
        System.out.printf("%-28s %10.0f %9.2f %9.2f %8.1f%% %10.0f%n", name, latencies.length / seconds,
                percentile(latencies, 0.50), percentile(latencies, 0.99), stats.hitRate() * 100,
                (repository.readCount() - readsBefore) / seconds);
    }

    /** Trả về latency (ns) đã sắp xếp của các lần ĐỌC. */
    private long[] load(double writeRatio, LongConsumer read, Duration duration) throws Exception {
        long deadline = System.nanoTime() + duration.toNanos();
        List<Future<long[]>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(THREADS)) {
            for (int t = 0; t < THREADS; t++) {
                futures.add(pool.submit(() -> worker(writeRatio, read, deadline)));
            }
        }
        List<long[]> parts = new ArrayList<>();
        for (Future<long[]> future : futures) {
            parts.add(future.get());
        }
        long[] all = parts.stream().flatMapToLong(Arrays::stream).toArray();
        Arrays.sort(all);
        return all;
    }

    private long[] worker(double writeRatio, LongConsumer read, long deadline) {
        long[] samples = new long[1 << 20];
        int count = 0;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        while (System.nanoTime() < deadline && count < samples.length) {
            long id = nextId(random);
            if (random.nextDouble() < writeRatio) {
                service.changePrice(id, random.nextLong(1, 1_000_000));
                continue;
            }
            long start = System.nanoTime();
            read.accept(id);
            samples[count++] = System.nanoTime() - start;
        }
        return Arrays.copyOf(samples, count);
    }

    private long nextId(ThreadLocalRandom random) {
        int index = Arrays.binarySearch(zipfCdf, random.nextDouble());
        return Math.min(index < 0 ? -index - 1 : index, PRODUCTS - 1) + 1L;
    }

    private static double[] zipfCdf(int size) {
        double[] cdf = new double[size];
        double sum = 0;
        for (int i = 0; i < size; i++) {
            sum += 1.0 / (i + 1);
            cdf[i] = sum;
        }
        for (int i = 0; i < size; i++) {
            cdf[i] /= sum;
        }
        return cdf;
    }

    private static double percentile(long[] sorted, double p) {
        return sorted.length == 0 ? Double.NaN : sorted[(int) Math.min(sorted.length - 1, p * sorted.length)] / 1e6;
    }
}
