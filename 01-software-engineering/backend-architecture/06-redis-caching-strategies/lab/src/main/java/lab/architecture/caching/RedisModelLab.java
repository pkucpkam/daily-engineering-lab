package lab.architecture.caching;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

/** Ba hệ quả nhìn thấy được của mô hình "một thread chạy lệnh". */
public final class RedisModelLab {
    private static final int COMMANDS = 10_000;
    private static final int BATCH = 100;
    private static final int KEYSPACE = 1_000_000;

    private final StringRedisTemplate redis;
    private final LettuceConnectionFactory slowClient;

    private RedisModelLab(StringRedisTemplate redis, LettuceConnectionFactory slowClient) {
        this.redis = redis;
        this.slowClient = slowClient;
    }

    public static void main(String[] args) throws Exception {
        try (ConfigurableApplicationContext context = LabContext.start()) {
            LettuceConnectionFactory main = context.getBean(LettuceConnectionFactory.class);
            // Connection riêng cho lệnh chậm: chứng minh PING chờ vì SERVER bận, không phải vì chung socket
            LettuceConnectionFactory slowClient = new LettuceConnectionFactory(main.getStandaloneConfiguration());
            slowClient.afterPropertiesSet();
            slowClient.start();
            StringRedisTemplate redis = context.getBean(StringRedisTemplate.class);
            redis.execute((RedisConnection c) -> {
                c.serverCommands().flushDb();
                return null;
            });
            RedisModelLab lab = new RedisModelLab(redis, slowClient);
            lab.roundTrips();
            lab.atomicity();
            lab.slowCommandBlocksEveryone();
            slowClient.destroy();
        }
    }

    private void roundTrips() {
        redis.opsForValue().set("k", "v");
        List<String> batchKeys = IntStream.range(0, BATCH).mapToObj(i -> "k").toList();
        IntStream.range(0, 2000).forEach(i -> redis.opsForValue().get("k")); // warm-up JIT

        System.out.println("\n[1] " + COMMANDS + " GET, 1 thread phía client");
        timed("từng lệnh một", i -> redis.opsForValue().get("k"), COMMANDS);
        timed("pipeline " + BATCH, i -> redis.executePipelined((RedisConnection c) -> {
            batchKeys.forEach(key -> c.stringCommands().get(key.getBytes()));
            return null;
        }), COMMANDS / BATCH);
        timed("MGET " + BATCH, i -> redis.opsForValue().multiGet(batchKeys), COMMANDS / BATCH);
    }

    private static void timed(String name, IntConsumer action, int iterations) {
        long start = System.nanoTime();
        IntStream.range(0, iterations).forEach(action);
        double millis = (System.nanoTime() - start) / 1e6;
        System.out.printf("    %-16s %8.0f ms  (%,.0f GET/s)%n", name, millis, COMMANDS / millis * 1000);
    }

    private void atomicity() {
        redis.delete(List.of("incr", "getset"));
        inParallel(i -> redis.opsForValue().increment("incr"));
        redis.opsForValue().set("getset", "0");
        inParallel(i -> {
            long value = Long.parseLong(redis.opsForValue().get("getset"));
            redis.opsForValue().set("getset", Long.toString(value + 1));
        });
        System.out.println("\n[2] 50 thread, tổng 10.000 lần +1");
        System.out.println("    INCR             = " + redis.opsForValue().get("incr"));
        System.out.println("    GET rồi SET      = " + redis.opsForValue().get("getset"));
    }

    private static void inParallel(IntConsumer action) {
        try (ExecutorService pool = Executors.newFixedThreadPool(50)) {
            IntStream.range(0, COMMANDS).forEach(i -> pool.submit(() -> action.accept(i)));
        }
    }

    private void slowCommandBlocksEveryone() {
        RedisScript<Long> fill = RedisScript.of("""
                for i = tonumber(ARGV[1]), tonumber(ARGV[2]) do redis.call('SET', 'fill:' .. i, 'x') end
                return 1""", Long.class);
        int chunk = 10_000; // từng đoạn nhỏ để chính script nạp dữ liệu không vượt timeout 200 ms
        for (int from = 0; from < KEYSPACE; from += chunk) {
            redis.execute(fill, List.of(), Integer.toString(from), Integer.toString(from + chunk - 1));
        }
        System.out.println("\n[3] PING liên tục trong khi client KHÁC duyệt " + redis.getConnectionFactory()
                .getConnection().serverCommands().dbSize() + " key");
        report("không có gì chạy", pingWhile(() -> pause(500)));
        report("KEYS nomatch:*", pingWhile(() -> withSlowClient(c -> c.keyCommands().keys("nomatch:*".getBytes()))));
        report("SCAN COUNT 1000", pingWhile(() -> withSlowClient(c -> {
            try (Cursor<byte[]> cursor = c.keyCommands()
                    .scan(ScanOptions.scanOptions().match("nomatch:*").count(1000).build())) {
                cursor.forEachRemaining(key -> { });
            }
        })));
    }

    private void withSlowClient(java.util.function.Consumer<RedisConnection> action) {
        try (RedisConnection connection = slowClient.getConnection()) {
            action.accept(connection);
        }
    }

    /** Trả về latency PING (ns), đã sắp xếp, đo trong suốt thời gian {@code background} chạy. */
    private long[] pingWhile(Runnable background) {
        List<Long> samples = new ArrayList<>();
        try (RedisConnection connection = redis.getConnectionFactory().getConnection()) {
            connection.ping();
            CompletableFuture<Void> running = CompletableFuture.runAsync(background);
            while (!running.isDone()) {
                long start = System.nanoTime();
                connection.ping();
                samples.add(System.nanoTime() - start);
            }
            running.join();
        }
        return samples.stream().mapToLong(Long::longValue).sorted().toArray();
    }

    private static void report(String name, long[] sorted) {
        System.out.printf("    %-18s %6d PING · p50 %6.2f ms · max %7.2f ms · tổng %6.0f ms%n", name, sorted.length,
                sorted[sorted.length / 2] / 1e6, sorted[sorted.length - 1] / 1e6, Arrays.stream(sorted).sum() / 1e6);
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
