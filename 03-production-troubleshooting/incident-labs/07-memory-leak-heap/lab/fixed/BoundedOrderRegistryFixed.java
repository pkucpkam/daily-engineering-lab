package lab.incident.heapleak.fixed;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Bản sửa tham chiếu độc lập (tương thích Java 7+ / JBoss AS 7.1.1 hoặc Caffeine trên Java 21):
 * 1) Cache luôn có ngưỡng giới hạn cứng (maxEntries) hoặc TTL, không bao giờ phình vô hạn.
 * 2) Mọi listener đăng ký theo request/session đều được gỡ bằng try/finally.
 * 3) Tránh giữ byte[] nặng dài hạn trong listener closure.
 */
public final class BoundedOrderRegistryFixed {

    public interface OrderListener {
        void onOrderDispatched(String orderId);
    }

    private final Map<String, byte[]> boundedCache;
    private final List<OrderListener> listeners = new CopyOnWriteArrayList<>();

    public BoundedOrderRegistryFixed(final int maxEntries) {
        this.boundedCache = Collections.synchronizedMap(new LinkedHashMap<String, byte[]>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, byte[]> eldest) {
                return size() > maxEntries;
            }
        });
    }

    public void handleOrder(final String orderId) {
        boundedCache.put(orderId, new byte[64 * 1024]);
        OrderListener listener = id -> {
            // xử lý sự kiện nhẹ, không giữ buffer lớn kéo dài
        };
        listeners.add(listener);
        try {
            for (OrderListener l : listeners) {
                l.onOrderDispatched(orderId);
            }
        } finally {
            listeners.remove(listener);
        }
    }

    public static void main(String[] args) {
        BoundedOrderRegistryFixed fixed = new BoundedOrderRegistryFixed(64);
        for (int i = 1; i <= 5_000; i++) {
            fixed.handleOrder("ORD-" + i);
        }
        System.out.printf("Processed 5000 requests cleanly | cacheSize=%d | activeListeners=%d%n",
                fixed.boundedCache.size(), fixed.listeners.size());
    }
}

