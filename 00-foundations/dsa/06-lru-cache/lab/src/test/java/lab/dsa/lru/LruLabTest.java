package lab.dsa.lru;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

class LruLabTest {

    @Test
    void handcraftedLruCacheEvictsLeastRecentlyUsedInConstantTime() {
        HandcraftedLruCache<String, Integer> cache = new HandcraftedLruCache<>(2);
        cache.put("k1", 1);
        cache.put("k2", 2);
        // Truy cập k1 -> k2 trở thành LRU
        assertThat(cache.get("k1")).isEqualTo(1);
        cache.put("k3", 3);

        assertThat(cache.containsKey("k1")).isTrue();
        assertThat(cache.containsKey("k2")).isFalse();
        assertThat(cache.containsKey("k3")).isTrue();
        assertThat(cache.size()).isEqualTo(2);

        // Cập nhật giá trị khóa đang tồn tại không làm tăng size và đẩy lên MRU
        cache.put("k1", 10);
        cache.put("k4", 4);
        assertThat(cache.get("k1")).isEqualTo(10);
        assertThat(cache.containsKey("k3")).isFalse();
    }

    @Test
    void shardedLruCacheIsThreadSafeAndRespectsSegmentBounds() throws Exception {
        int capacity = 256;
        ShardedLruCache<Integer, String> cache = new ShardedLruCache<>(capacity, 16);
        int threads = 8;

        try (var pool = Executors.newFixedThreadPool(threads)) {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final int offset = t * 1_000;
                tasks.add(() -> {
                    for (int i = 0; i < 5_000; i++) {
                        int key = (i + offset) % 600;
                        cache.put(key, "val-" + key);
                        cache.get(key);
                    }
                    return null;
                });
            }
            for (Future<Void> f : pool.invokeAll(tasks)) {
                f.get();
            }
        }
        assertThat(cache.totalSize()).isLessThanOrEqualTo(capacity);
        assertThat(cache.totalSize()).isGreaterThan(0);
    }

    @Test
    void coldScanDestroysPureLruWhileSegmentedCacheRetainsHotSet() {
        var report = ScanPatternDemo.runScanScenario(600, 1_000, 1_500);

        assertThat(report.pureLruHitRateBeforeScan()).isEqualTo(100.0);
        // Quét 1.500 key lạnh (> cap 1.000) làm Pure LRU mất sạch 600 hot keys -> 0%!
        assertThat(report.pureLruHitRateAfterScan()).isEqualTo(0.0);
        // Segmented 2Q giữ được hot keys ở Protected zone (600/600 = 100%)
        assertThat(report.segmentedLruHitRateAfterScan()).isEqualTo(100.0);
    }
}
