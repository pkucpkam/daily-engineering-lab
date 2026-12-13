package lab.architecture.restapi;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lưu trữ in-memory, sắp xếp "mới nhất trước" theo (createdAt desc, id desc) — giống một index B-tree
 * trên (created_at DESC, id DESC) trong PostgreSQL. Thời gian lấy từ đồng hồ tăng dần 1ms mỗi đơn để test ổn định.
 */
public class OrderStore {
    static final Comparator<Order> NEWEST_FIRST =
            Comparator.comparing(Order::createdAt).thenComparing(Order::id).reversed();

    private final Map<String, Order> byId = new ConcurrentHashMap<>();
    private final ConcurrentSkipListSet<Order> sorted = new ConcurrentSkipListSet<>(NEWEST_FIRST);
    private final AtomicLong clock = new AtomicLong(Instant.parse("2026-12-01T00:00:00Z").toEpochMilli());
    private final AtomicLong seq = new AtomicLong();

    public Order create(CreateOrderRequest r) {
        String id = "ord_" + String.format("%06d", seq.incrementAndGet());
        Order o = new Order(id, r.customerId(), r.amount(), "PLACED", r.note(), Instant.ofEpochMilli(clock.incrementAndGet()));
        byId.put(id, o);
        sorted.add(o);
        return o;
    }

    public Optional<Order> find(String id) {
        return Optional.ofNullable(byId.get(id));
    }

    public synchronized Order replace(Order updated) {
        Order old = byId.put(updated.id(), updated);
        if (old != null) sorted.remove(old);
        sorted.add(updated);
        return updated;
    }

    /** Offset pagination: bỏ qua `offset` phần tử đầu. Chi phí O(offset) — DB cũng phải đọc rồi bỏ. */
    public List<Order> pageByOffset(int offset, int limit) {
        return sorted.stream().skip(offset).limit(limit).toList();
    }

    /** Keyset (cursor) pagination: lấy các phần tử SAU vị trí (createdAt, id) của phần tử cuối trang trước. */
    public List<Order> pageAfter(Instant createdAt, String id, int limit) {
        List<Order> out = new ArrayList<>(limit);
        Order probe = new Order(id, null, 0, null, null, createdAt);
        for (Order o : (createdAt == null ? sorted : sorted.tailSet(probe, false))) {
            if (out.size() == limit) break;
            out.add(o);
        }
        return out;
    }

    public void clear() {
        byId.clear();
        sorted.clear();
    }
}
