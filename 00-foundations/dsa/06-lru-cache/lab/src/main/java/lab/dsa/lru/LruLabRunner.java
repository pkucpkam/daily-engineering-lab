package lab.dsa.lru;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Runner thực nghiệm cho DSA-06:
 * 1) HandcraftedLruCache O(1) eviction sequence
 * 2) Benchmark đồng thời 8 threads: GlobalLockedLruCache vs ShardedLruCache(16)
 * 3) Scan pattern pollution: Pure LRU vs Segmented Two-Queue LRU.
 */
public final class LruLabRunner {

    public static void main(String[] args) throws Exception {
        System.out.println("=== [1] HandcraftedLruCache O(1) Eviction Order (cap=3) ===");
        HandcraftedLruCache<String, Integer> lru = new HandcraftedLruCache<>(3);
        lru.put("A", 1);
        lru.put("B", 2);
        lru.put("C", 3);
        lru.get("A");      // Đẩy A lên MRU; lúc này B là LRU lâu nhất!
        lru.put("D", 4);   // Đuổi B!
        System.out.printf("contains(A)=%s | contains(B)=%s | contains(C)=%s | contains(D)=%s%n%n",
                lru.containsKey("A"), lru.containsKey("B"), lru.containsKey("C"), lru.containsKey("D"));

        System.out.println("=== [2] Benchmark 8 threads x 500.000 ops (sau warmup): Global Lock vs Sharded LRU (16 shards) ===");
        int threads = 8;
        int opsPerThread = 500_000;
        // Warmup JIT
        benchmarkConcurrent(threads, 50_000, true);
        benchmarkConcurrent(threads, 50_000, false);

        long globalMs = benchmarkConcurrent(threads, opsPerThread, true);
        long shardedMs = benchmarkConcurrent(threads, opsPerThread, false);
        System.out.printf("GlobalLockedLruCache   (1 lock)    : %d ms%n", globalMs);
        System.out.printf("ShardedLruCache        (16 shards) : %d ms (nhanh hon %.2fx)%n%n",
                shardedMs, (double) globalMs / Math.max(1, shardedMs));

        System.out.println("=== [3] Scan Pattern Pollution (cache cap=1000, hot=600 keys, cold scan=1500 keys) ===");
        var scanReport = ScanPatternDemo.runScanScenario(600, 1_000, 1_500);
        System.out.printf("Pure LRU      -> Before scan: %5.1f%% | After cold scan: %5.1f%% (bi xoa sach!)%n",
                scanReport.pureLruHitRateBeforeScan(), scanReport.pureLruHitRateAfterScan());
        System.out.printf("Segmented 2Q  -> Before scan: %5.1f%% | After cold scan: %5.1f%% (giu nguyen hot set!)%n",
                scanReport.segmentedLruHitRateBeforeScan(), scanReport.segmentedLruHitRateAfterScan());
    }

    private static long benchmarkConcurrent(int threads, int opsPerThread, boolean globalLock) throws Exception {
        var global = globalLock ? new ShardedLruCache.GlobalLockedLruCache<Integer, Integer>(4096) : null;
        var sharded = globalLock ? null : new ShardedLruCache<Integer, Integer>(4096, 16);

        try (var pool = Executors.newFixedThreadPool(threads)) {
            List<Callable<Integer>> tasks = new ArrayList<>(threads);
            for (int t = 0; t < threads; t++) {
                final int seed = t + 1;
                tasks.add(() -> {
                    Random rnd = new Random(seed);
                    int hits = 0;
                    for (int i = 0; i < opsPerThread; i++) {
                        int key = rnd.nextInt(5_000);
                        if ((i & 3) == 0) {
                            if (globalLock) global.put(key, i);
                            else sharded.put(key, i);
                        } else {
                            Integer v = globalLock ? global.get(key) : sharded.get(key);
                            if (v != null) hits++;
                        }
                    }
                    return hits;
                });
            }
            long start = System.nanoTime();
            List<Future<Integer>> futures = pool.invokeAll(tasks);
            for (Future<Integer> f : futures) {
                f.get();
            }
            return (System.nanoTime() - start) / 1_000_000;
        }
    }
}
