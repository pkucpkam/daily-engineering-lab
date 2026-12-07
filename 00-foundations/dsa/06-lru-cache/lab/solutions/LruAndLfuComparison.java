package lab.dsa.lru.solutions;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;

/**
 * Lời giải tham khảo E7/E8:
 * 1) LruViaLinkedHashMap: dùng LinkedHashMap(cap, 0.75f, accessOrder=true) + removeEldestEntry.
 * 2) ConstantTimeLfuCache: LFU chuẩn O(1) dùng minFreq + Map<freq, LinkedHashSet<K>> để so sánh với LRU.
 */
public final class LruAndLfuComparison {

    public static <K, V> Map<K, V> newLruLinkedHashMap(int maxEntries) {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > maxEntries;
            }
        };
    }

    public static final class ConstantTimeLfuCache<K, V> {
        private final int capacity;
        private final Map<K, V> values = new HashMap<>();
        private final Map<K, Integer> counts = new HashMap<>();
        private final Map<Integer, LinkedHashSet<K>> buckets = new HashMap<>();
        private int minFreq = 0;

        public ConstantTimeLfuCache(int capacity) {
            this.capacity = capacity;
        }

        public V get(K key) {
            if (!values.containsKey(key)) {
                return null;
            }
            touch(key);
            return values.get(key);
        }

        public void put(K key, V value) {
            if (capacity <= 0) {
                return;
            }
            if (values.containsKey(key)) {
                values.put(key, value);
                touch(key);
                return;
            }
            if (values.size() >= capacity) {
                LinkedHashSet<K> minBucket = buckets.get(minFreq);
                K victim = minBucket.iterator().next();
                minBucket.remove(victim);
                values.remove(victim);
                counts.remove(victim);
            }
            values.put(key, value);
            counts.put(key, 1);
            buckets.computeIfAbsent(1, ignored -> new LinkedHashSet<>()).add(key);
            minFreq = 1;
        }

        private void touch(K key) {
            int oldFreq = counts.get(key);
            counts.put(key, oldFreq + 1);
            buckets.get(oldFreq).remove(key);
            if (oldFreq == minFreq && buckets.get(oldFreq).isEmpty()) {
                minFreq++;
            }
            buckets.computeIfAbsent(oldFreq + 1, ignored -> new LinkedHashSet<>()).add(key);
        }
    }

    public static void main(String[] args) {
        var lru = newLruLinkedHashMap(2);
        lru.put("hot", 1);
        lru.put("cold", 2);
        lru.get("hot");
        lru.put("new", 3);
        System.out.println("LinkedHashMap LRU keys: " + lru.keySet());

        var lfu = new ConstantTimeLfuCache<String, Integer>(2);
        lfu.put("hot", 1);
        lfu.get("hot");
        lfu.get("hot"); // freq=3
        lfu.put("scan-1", 2); // freq=1
        lfu.put("scan-2", 3); // Đuổi scan-1 (freq=1), giữ lại hot (freq=3)!
        System.out.println("LFU kept 'hot': " + (lfu.get("hot") != null) + " | evicted 'scan-1': " + (lfu.get("scan-1") == null));
    }
}

