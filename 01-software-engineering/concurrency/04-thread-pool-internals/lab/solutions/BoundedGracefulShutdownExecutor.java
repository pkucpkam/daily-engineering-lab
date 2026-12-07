import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

/**
 * Production-grade bounded ThreadPoolExecutor builder with named non-daemon workers,
 * CallerRunsPolicy backpressure metrics, prestartCoreThread option, and two-phase shutdown.
 *
 * Run standalone: java BoundedGracefulShutdownExecutor.java
 */
public class BoundedGracefulShutdownExecutor {

    public static final class NamedThreadFactory implements ThreadFactory {
        private final String prefix;
        private final AtomicInteger counter = new AtomicInteger(1);

        public NamedThreadFactory(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, prefix + "-" + counter.getAndIncrement());
            t.setDaemon(false);
            return t;
        }
    }

    public static ThreadPoolExecutor buildBoundedPool(
            String poolName,
            int core,
            int max,
            int queueCapacity,
            LongAdder backpressureEvents) {
        RejectedExecutionHandler policy = (r, executor) -> {
            backpressureEvents.increment();
            new ThreadPoolExecutor.CallerRunsPolicy().rejectedExecution(r, executor);
        };
        return new ThreadPoolExecutor(
                core,
                max,
                30L, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                new NamedThreadFactory(poolName),
                policy);
    }

    public static void shutdownGracefully(ThreadPoolExecutor pool, long timeout, TimeUnit unit) {
        pool.shutdown();
        try {
            if (!pool.awaitTermination(timeout, unit)) {
                List<Runnable> dropped = pool.shutdownNow();
                System.err.println("Forced shutdown, dropped queued tasks: " + dropped.size());
                if (!pool.awaitTermination(timeout, unit)) {
                    System.err.println("Pool did not terminate cleanly");
                }
            }
        } catch (InterruptedException ex) {
            pool.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    public static void main(String[] args) throws Exception {
        LongAdder backpressureHits = new LongAdder();
        ThreadPoolExecutor pool = buildBoundedPool("order-io", 2, 4, 4, backpressureHits);

        List<Future<String>> futures = new ArrayList<>();
        for (int i = 1; i <= 14; i++) {
            final int id = i;
            futures.add(pool.submit(() -> {
                Thread.sleep(40);
                return "task-" + id + "@" + Thread.currentThread().getName();
            }));
        }

        int ranOnCaller = 0;
        for (Future<String> f : futures) {
            if (f.get().endsWith("@main")) {
                ranOnCaller++;
            }
        }
        shutdownGracefully(pool, 5, TimeUnit.SECONDS);

        System.out.println("Completed tasks=" + futures.size()
                + " | largestPoolSize=" + pool.getLargestPoolSize()
                + " | backpressureHits=" + backpressureHits.sum()
                + " | ranOnMainThread=" + ranOnCaller);
    }
}
