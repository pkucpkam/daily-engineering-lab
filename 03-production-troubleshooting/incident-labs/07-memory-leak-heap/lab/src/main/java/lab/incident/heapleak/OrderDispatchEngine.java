package lab.incident.heapleak;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bộ xử lý đơn hàng mô phỏng sự cố production v2.14.0:
 * - Chế độ buggy: giữ snapshot trong static ConcurrentHashMap không giới hạn + đăng ký
 *   OrderListener cho mỗi request xuất báo cáo nhưng quên unsubscribe().
 * - Chế độ fixed: dùng bounded LRU cache (maxEntries) + luôn unsubscribe() trong finally.
 */
public final class OrderDispatchEngine {

    public static final class OrderSnapshot {
        private final String orderId;
        private final byte[] payload;

        public OrderSnapshot(String orderId, int payloadBytes) {
            this.orderId = orderId;
            this.payload = new byte[payloadBytes];
        }

        public String orderId() {
            return orderId;
        }

        public int sizeBytes() {
            return payload.length;
        }
    }

    private final boolean boundedMode;
    private final int maxCacheEntries;
    private final Map<String, OrderSnapshot> unboundedCache = new ConcurrentHashMap<>();
    private final Map<String, OrderSnapshot> boundedCache;
    private final OrderEventBus eventBus = new OrderEventBus();

    public OrderDispatchEngine(boolean boundedMode, int maxCacheEntries) {
        this.boundedMode = boundedMode;
        this.maxCacheEntries = maxCacheEntries;
        this.boundedCache = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, OrderSnapshot> eldest) {
                return size() > maxCacheEntries;
            }
        });
    }

    public void processOrderRequest(String orderId, int cachePayloadBytes, int listenerBufferBytes) {
        OrderSnapshot snapshot = new OrderSnapshot(orderId, cachePayloadBytes);
        if (boundedMode) {
            boundedCache.put(orderId, snapshot);
        } else {
            unboundedCache.put(orderId, snapshot);
        }

        // Listener giữ tham chiếu tới buffer xuất hóa đơn/báo cáo của request hiện tại
        byte[] exportBuffer = new byte[listenerBufferBytes];
        OrderEventBus.OrderListener requestListener = id -> {
            if (id.equals(orderId)) {
                exportBuffer[0] = 1;
            }
        };

        eventBus.subscribe(requestListener);
        try {
            eventBus.publish(orderId);
        } finally {
            if (boundedMode) {
                eventBus.unsubscribe(requestListener);
            }
        }
    }

    public int cachedEntriesCount() {
        return boundedMode ? boundedCache.size() : unboundedCache.size();
    }

    public int activeListenerCount() {
        return eventBus.activeListenerCount();
    }

    public int maxCacheEntries() {
        return maxCacheEntries;
    }
}

