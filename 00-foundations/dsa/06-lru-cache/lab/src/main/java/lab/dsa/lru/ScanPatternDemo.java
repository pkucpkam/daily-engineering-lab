package lab.dsa.lru;

import java.util.HashMap;
import java.util.Map;

/**
 * Minh họa điểm mù kinh điển của LRU thuần: Scan Pattern Pollution!
 *
 * <p>So sánh Pure LRU vs Segmented Two-Queue LRU (gồm Probation queue cho dữ liệu mới vào 1 lần
 * và Protected queue cho dữ liệu được hit >= 2 lần, tương tự InnoDB Midpoint / ý tưởng W-TinyLFU).
 */
public final class ScanPatternDemo {

    public record ScanImpactReport(
            double pureLruHitRateBeforeScan,
            double pureLruHitRateAfterScan,
            double segmentedLruHitRateBeforeScan,
            double segmentedLruHitRateAfterScan) {
    }

    /**
     * Cache 2 vùng đơn giản (Probation 30% + Protected 70%):
     * - Item mới put lần đầu vào Probation (không đẩy ngay Protected hot keys).
     * - Chỉ khi item ở Probation được đọc trúng lần thứ 2 mới được thăng hạng lên Protected!
     */
    public static final class SegmentedTwoQueueCache<K, V> {
        private final HandcraftedLruCache<K, V> probation;
        private final HandcraftedLruCache<K, V> protectedZone;

        public SegmentedTwoQueueCache(int totalCapacity) {
            int protCap = Math.max(1, (int) (totalCapacity * 0.7));
            int probCap = Math.max(1, totalCapacity - protCap);
            this.probation = new HandcraftedLruCache<>(probCap);
            this.protectedZone = new HandcraftedLruCache<>(protCap);
        }

        public V get(K key) {
            V v = protectedZone.get(key);
            if (v != null) {
                return v;
            }
            V probVal = probation.get(key);
            if (probVal != null) {
                // Hit lần 2 -> thăng hạng lên Protected để tránh bị scan lạnh quét sạch!
                protectedZone.put(key, probVal);
                return probVal;
            }
            return null;
        }

        public void put(K key, V value) {
            if (protectedZone.containsKey(key)) {
                protectedZone.put(key, value);
                return;
            }
            probation.put(key, value);
        }
    }

    public static ScanImpactReport runScanScenario(int hotWorkingSet, int cacheCapacity, int coldScanSize) {
        HandcraftedLruCache<Integer, String> pureLru = new HandcraftedLruCache<>(cacheCapacity);
        SegmentedTwoQueueCache<Integer, String> segmented = new SegmentedTwoQueueCache<>(cacheCapacity);

        // Phase 1: Nạp tập hot keys và truy cập lại lần 2 để mô phỏng dữ liệu thực sự nóng
        for (int k = 0; k < hotWorkingSet; k++) {
            pureLru.put(k, "hot-" + k);
            pureLru.get(k);
            segmented.put(k, "hot-" + k);
            segmented.get(k);
        }

        double pureBefore = measureHotHits(pureLru::get, hotWorkingSet);
        double segBefore = measureHotHits(segmented::get, hotWorkingSet);

        // Phase 2: Một job export/crawl quét tuần tự coldScanSize key lạnh (mỗi key chỉ đọc 1 lần!)
        for (int cold = 1_000_000; cold < 1_000_000 + coldScanSize; cold++) {
            if (pureLru.get(cold) == null) {
                pureLru.put(cold, "cold-" + cold);
            }
            if (segmented.get(cold) == null) {
                segmented.put(cold, "cold-" + cold);
            }
        }

        // Phase 3: Đo lại hit rate của tập hot keys ngay sau đợt scan!
        double pureAfter = measureHotHits(pureLru::get, hotWorkingSet);
        double segAfter = measureHotHits(segmented::get, hotWorkingSet);
        return new ScanImpactReport(pureBefore, pureAfter, segBefore, segAfter);
    }

    private static double measureHotHits(java.util.function.IntFunction<String> getter, int hotWorkingSet) {
        int hits = 0;
        for (int k = 0; k < hotWorkingSet; k++) {
            if (getter.apply(k) != null) {
                hits++;
            }
        }
        return (hits * 100.0) / hotWorkingSet;
    }
}
