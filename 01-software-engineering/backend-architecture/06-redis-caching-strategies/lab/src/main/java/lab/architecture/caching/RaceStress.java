package lab.architecture.caching;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Mỗi vòng: 2 writer và 4 reader lao vào cùng một key trong cửa sổ 5 ms. Khi tất cả xong, cache còn giữ
 * version cũ hơn DB nghĩa là mọi lần đọc sau đó đều sai cho tới khi hết TTL.
 */
public final class RaceStress {
    private static final int ROUNDS = 1000;
    private static final int WRITERS = 2;
    private static final int READERS = 4;
    private static final long WINDOW_NANOS = 5_000_000;

    private RaceStress() {
    }

    public static void main(String[] args) throws Exception {
        try (ConfigurableApplicationContext context = LabContext.start();
             ExecutorService pool = Executors.newFixedThreadPool(WRITERS + READERS)) {
            ProductRepository repository = context.getBean(ProductRepository.class);
            ProductCache cache = context.getBean(ProductCache.class);
            System.out.printf("%-30s %18s %18s%n", "strategy (" + ROUNDS + " rounds)", "stale, warm cache", "stale, cold cache");
            for (WriteStrategy strategy : WriteStrategy.values()) {
                int warm = countStaleRounds(strategy, true, repository, cache, pool);
                int cold = countStaleRounds(strategy, false, repository, cache, pool);
                System.out.printf("%-30s %18d %18d%n", strategy, warm, cold);
            }
        }
    }

    private static int countStaleRounds(WriteStrategy strategy, boolean warm, ProductRepository repository,
                                        ProductCache cache, ExecutorService pool) throws Exception {
        int stale = 0;
        for (int round = 0; round < ROUNDS; round++) {
            long id = 1 + round % 1000;
            cache.evict(id);
            if (warm) {
                repository.find(id).ifPresent(cache::put);
            }
            List<Future<?>> tasks = new ArrayList<>();
            for (int w = 0; w < WRITERS; w++) {
                tasks.add(pool.submit(() -> {
                    spinRandomly();
                    strategy.write(repository, cache, id, ThreadLocalRandom.current().nextLong(1, 1_000_000));
                }));
            }
            for (int r = 0; r < READERS; r++) {
                tasks.add(pool.submit(() -> {
                    spinRandomly();
                    strategy.read(repository, cache, id);
                }));
            }
            for (Future<?> task : tasks) {
                task.get();
            }
            long dbVersion = repository.currentVersion(id);
            if (cache.get(id).filter(cached -> cached.version() < dbVersion).isPresent()) {
                stale++;
            }
        }
        return stale;
    }

    /** Quay vòng thay vì sleep: sleep trên Windows có độ phân giải quá thô cho cửa sổ vài ms. */
    private static void spinRandomly() {
        long until = System.nanoTime() + ThreadLocalRandom.current().nextLong(WINDOW_NANOS);
        while (System.nanoTime() < until) {
            Thread.onSpinWait();
        }
    }
}
