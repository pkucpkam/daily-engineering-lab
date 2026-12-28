package lab.incident.starvation;

import java.io.PrintStream;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

/**
 * quote-service · GET /api/quotes/{id}: ghép giá từ 3 nguồn (giá gốc, khuyến mãi, phí vận chuyển).
 * Chạy: mvn -q compile exec:java -Dexec.args="--mode=buggy --concurrency=16"
 */
public final class QuoteApp implements AutoCloseable {

    static ThreadFactory named(String prefix) {
        AtomicInteger n = new AtomicInteger();
        return r -> {
            Thread t = new Thread(r, prefix + "-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
    }

    /** Lời gọi downstream (HTTP) ~50ms — chặn thread. */
    static int downstream(String source, int id) {
        try {
            Thread.sleep(50);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return source.length() * 100 + id % 7;
    }

    final String mode;
    final ExecutorService quotePool;   // v6.0: MỘT pool dùng cho cả request và việc con
    final ExecutorService ioPool;      // bản sửa: pool riêng cho I/O downstream

    public QuoteApp(String mode, int poolSize) {
        this.mode = mode;
        ThreadPoolExecutor qp = (ThreadPoolExecutor) Executors.newFixedThreadPool(poolSize, named("quote-worker"));
        qp.prestartAllCoreThreads(); // trạng thái ổn định của server đã chạy lâu: đủ thread, đang rảnh
        this.quotePool = qp;
        this.ioPool = Executors.newFixedThreadPool(64, named("quote-io"));
    }

    /** v6.0 — chạy trên quotePool, rồi fan-out 3 việc con lên CHÍNH quotePool và join(). */
    int buildQuote(int id) {
        CompletableFuture<Integer> base = CompletableFuture.supplyAsync(() -> downstream("base-price", id), quotePool);
        CompletableFuture<Integer> promo = CompletableFuture.supplyAsync(() -> downstream("promotion", id), quotePool);
        CompletableFuture<Integer> ship = CompletableFuture.supplyAsync(() -> downstream("shipping", id), quotePool);
        return base.join() - promo.join() + ship.join();   // thread của quotePool chặn chờ việc con xếp sau nó
    }

    /** Bản sửa: việc con chạy trên ioPool (bulkhead), không chiếm thread của pool cha. */
    int buildQuoteBulkhead(int id) {
        CompletableFuture<Integer> base = CompletableFuture.supplyAsync(() -> downstream("base-price", id), ioPool);
        CompletableFuture<Integer> promo = CompletableFuture.supplyAsync(() -> downstream("promotion", id), ioPool);
        CompletableFuture<Integer> ship = CompletableFuture.supplyAsync(() -> downstream("shipping", id), ioPool);
        return base.join() - promo.join() + ship.join();
    }

    /** Controller: đẩy request vào quotePool (như @Async / executor của web framework). */
    public CompletableFuture<Integer> handle(int id, CountDownLatch allArrived) {
        return CompletableFuture.supplyAsync(() -> {
            awaitQuietly(allArrived);
            return "fixed".equals(mode) ? buildQuoteBulkhead(id) : buildQuote(id);
        }, quotePool);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public record LoadResult(String mode, int poolSize, int concurrency, int ok, int timeouts, long p50, long p99) {
        @Override
        public String toString() {
            return String.format("mode=%-5s pool=%d concurrency=%3d → ok=%3d timeouts(2s)=%3d p50=%5dms p99=%5dms",
                    mode, poolSize, concurrency, ok, timeouts, p50, p99);
        }
    }

    /** {@code concurrency} request đến cùng lúc; client chờ tối đa 2s mỗi request. */
    public LoadResult burst(int poolSize, int concurrency, PrintStream dumpOut) throws Exception {
        long t0 = System.nanoTime();
        List<CompletableFuture<Integer>> fs = new ArrayList<>();
        // Mọi request vào pool rồi mới bắt đầu xử lý. Thiếu chốt này, trên máy bận request đầu có thể
        // xong trước khi request cuối tới, và sự cố lúc có lúc không.
        CountDownLatch allArrived = new CountDownLatch(1);
        for (int i = 0; i < concurrency; i++) {
            fs.add(handle(i, allArrived));
        }
        allArrived.countDown();
        if (dumpOut != null) {
            Thread.sleep(500);
            threadDump(dumpOut);
        }
        int ok = 0;
        int timeouts = 0;
        List<Long> lat = new ArrayList<>();
        for (CompletableFuture<Integer> f : fs) {
            long left = TimeUnit.MILLISECONDS.toNanos(2000) - (System.nanoTime() - t0);
            try {
                f.get(Math.max(1, left), TimeUnit.NANOSECONDS);
                ok++;
                lat.add((System.nanoTime() - t0) / 1_000_000);
            } catch (TimeoutException e) {
                timeouts++;
            }
        }
        long[] s = lat.stream().mapToLong(Long::longValue).sorted().toArray();
        return new LoadResult(mode, poolSize, concurrency, ok, timeouts, s.length == 0 ? -1 : s[s.length / 2],
                s.length == 0 ? -1 : s[(int) (s.length * 0.99)]);
    }

    // ------------------------------------------------------------------ commonPool

    /** {@code streamThreads}: số thread thật sự tham gia parallelStream, kể cả thread gọi. */
    public record CommonPoolResult(String variant, int commonPoolParallelism, long parallelStreamMs, int streamThreads) {
        @Override
        public String toString() {
            return String.format("%-44s commonPool.parallelism=%d → parallelStream(tính hạng thành viên) = %5dms",
                    variant, commonPoolParallelism, parallelStreamMs);
        }
    }

    /** Một tác vụ CPU nhỏ dùng parallelStream (= commonPool) ở module khác: tính hạng thành viên. */
    static long loyaltyScoring() {
        return loyaltyScoring(ConcurrentHashMap.newKeySet());
    }

    private static long loyaltyScoring(Set<Thread> workers) {
        long t0 = System.nanoTime();
        long sum = IntStream.range(0, 48).parallel().mapToLong(i -> {
            workers.add(Thread.currentThread());
            long x = 0;
            for (int k = 0; k < 6_000_000; k++) {
                x += (k ^ i) % 7;
            }
            return x;
        }).sum();
        if (sum == 42) {
            System.out.print("");
        }
        return (System.nanoTime() - t0) / 1_000_000;
    }

    /**
     * {@code blockingTasks} lời gọi chặn 2s đưa vào supplyAsync KHÔNG truyền executor (→ commonPool),
     * đồng thời đo thời gian parallelStream của module khác.
     */
    public static CommonPoolResult commonPool(String variant, int blockingTasks, boolean dedicatedExecutor)
            throws Exception {
        ExecutorService dedicated = Executors.newFixedThreadPool(Math.max(1, blockingTasks), named("audit-io"));
        List<CompletableFuture<Void>> blockers = new ArrayList<>();
        for (int i = 0; i < blockingTasks; i++) {
            Runnable slowAudit = () -> {
                try {
                    Thread.sleep(2000); // ghi audit log sang hệ thống ngoài (chậm)
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            };
            blockers.add(dedicatedExecutor ? CompletableFuture.runAsync(slowAudit, dedicated)
                    : CompletableFuture.runAsync(slowAudit));
        }
        Thread.sleep(100);
        Set<Thread> workers = ConcurrentHashMap.newKeySet();
        long ms = loyaltyScoring(workers);
        CompletableFuture.allOf(blockers.toArray(new CompletableFuture[0])).get(30, TimeUnit.SECONDS);
        dedicated.shutdown();
        return new CommonPoolResult(variant, ForkJoinPool.getCommonPoolParallelism(), ms, workers.size());
    }

    // ------------------------------------------------------------------ thread dump

    static void threadDump(PrintStream out) {
        ThreadInfo[] infos = ManagementFactory.getThreadMXBean().dumpAllThreads(false, false, 30);
        Map<String, List<String>> byTop = new TreeMap<>();
        Map<String, ThreadInfo> sample = new TreeMap<>();
        for (ThreadInfo ti : infos) {
            if (!ti.getThreadName().startsWith("quote-")) {
                continue;
            }
            String key = ti.getThreadState() + " @ " + Arrays.stream(ti.getStackTrace())
                    .filter(f -> f.getClassName().startsWith("lab.") && !f.getMethodName().startsWith("lambda"))
                    .map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName())
                    .findFirst().orElse("(idle)");
            byTop.computeIfAbsent(key, k -> new ArrayList<>()).add(ti.getThreadName());
            sample.putIfAbsent(key, ti);
        }
        out.println("Thread dump (rút gọn — chỉ thread quote-*)");
        byTop.forEach((k, names) -> {
            out.println();
            out.println("=== " + names.size() + " threads " + k + "  " + names);
            ThreadInfo ti = sample.get(k);
            out.println("\"" + ti.getThreadName() + "\" " + ti.getThreadState());
            for (StackTraceElement f : ti.getStackTrace()) {
                out.println("    at " + f);
            }
        });
    }

    @Override
    public void close() {
        quotePool.shutdownNow();
        ioPool.shutdownNow();
    }

    public static void main(String[] args) throws Exception {
        String mode = "buggy";
        String dump = null;
        for (String a : args) {
            if (a.startsWith("--mode=")) {
                mode = a.substring(7);
            } else if (a.startsWith("--threadDump=")) {
                dump = a.substring(13);
            }
        }
        System.out.println("[1] quote-service, pool quote-worker = 8, mỗi request fan-out 3 lời gọi 50ms");
        for (int conc : new int[]{1, 2, 4, 8, 16}) {
            try (QuoteApp app = new QuoteApp(mode, 8)) {
                PrintStream ps = (dump != null && conc == 8) ? new PrintStream(dump, "UTF-8") : null;
                System.out.println("    " + app.burst(8, conc, ps));
                if (ps != null) {
                    ps.close();
                }
            }
        }
        System.out.println("[2] commonPool (" + Runtime.getRuntime().availableProcessors() + " logical CPU)");
        for (int i = 0; i < 5; i++) {
            loyaltyScoring(); // warm-up JIT
        }
        System.out.println("    " + commonPool("không có audit chặn", 0, false));
        int n = ForkJoinPool.getCommonPoolParallelism();
        System.out.println("    " + commonPool(n + " audit chặn 2s trong supplyAsync() mặc định", n, false));
        System.out.println("    " + commonPool(n + " audit chặn 2s trên executor riêng", n, true));
    }
}
