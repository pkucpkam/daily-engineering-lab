package lab.dsa.lru;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * So sánh 2 cách làm LRU Cache thread-safe:
 * 1) GlobalLockedLruCache: 1 khóa synchronized chung cho toàn bảng (get cũng chặn lẫn nhau!).
 * 2) ShardedLruCache (Lock Striping): chia thành S = 2^k shard độc lập, mỗi shard có lock riêng
 *    (tương tự kiến trúc Segment của Guava Cache / ConcurrentHashMap Java 7).
 */
public final class ShardedLruCache<K, V> {

    public static final class GlobalLockedLruCache<K, V> {
        private final LinkedHashMap<K, V> map;

        public GlobalLockedLruCache(int capacity) {
            this.map = new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                    return size() > capacity;
                }
            };
        }

        public synchronized V get(K key) {
            return map.get(key);
        }

        public synchronized V put(K key, V value) {
            return map.put(key, value);
        }

        public synchronized int size() {
            return map.size();
        }
    }

    private static final class Segment<K, V> {
        private final ReentrantLock lock = new ReentrantLock();
        private final HandcraftedLruCache<K, V> lru;

        Segment(int capacity) {
            this.lru = new HandcraftedLruCache<>(capacity);
        }
    }

    private final Segment<K, V>[] segments;
    private final int mask;

    @SuppressWarnings("unchecked")
    public ShardedLruCache(int totalCapacity, int shardCountPowerOfTwo) {
        if (shardCountPowerOfTwo < 1 || (shardCountPowerOfTwo & (shardCountPowerOfTwo - 1)) != 0) {
            throw new IllegalArgumentException("shardCount must be a power of 2");
        }
        int perShard = Math.max(1, (totalCapacity + shardCountPowerOfTwo - 1) / shardCountPowerOfTwo);
        this.segments = new Segment[shardCountPowerOfTwo];
        for (int i = 0; i < shardCountPowerOfTwo; i++) {
            segments[i] = new Segment<>(perShard);
        }
        this.mask = shardCountPowerOfTwo - 1;
    }

    public V get(K key) {
        Segment<K, V> seg = segmentFor(key);
        seg.lock.lock();
        try {
            return seg.lru.get(key);
        } finally {
            seg.lock.unlock();
        }
    }

    public V put(K key, V value) {
        Segment<K, V> seg = segmentFor(key);
        seg.lock.lock();
        try {
            return seg.lru.put(key, value);
        } finally {
            seg.lock.unlock();
        }
    }

    public int totalSize() {
        int sum = 0;
        for (Segment<K, V> seg : segments) {
            seg.lock.lock();
            try {
                sum += seg.lru.size();
            } finally {
                seg.lock.unlock();
            }
        }
        return sum;
    }

    private Segment<K, V> segmentFor(K key) {
        int h = key.hashCode();
        h ^= (h >>> 16);
        return segments[h & mask];
    }
}

