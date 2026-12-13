package lab.performance.measure;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

/**
 * Một endpoint "chậm" có sẵn: GET /quote?customer=..&sku=..
 * Bốn giai đoạn, mỗi giai đoạn tự báo thời gian của nó vào {@link StageTimer}.
 * Giả định "ai cũng nghĩ JSON chậm" — lab cho thấy thủ phạm thật nằm chỗ khác.
 *
 * <p>Cache dùng <b>đồng hồ ảo</b>: mỗi request coi như đến cách nhau {@code 1ms} (tải 1.000 req/s),
 * bất kể máy chạy nhanh hay chậm. Nhờ vậy tỉ lệ cache miss ổn định trên mọi máy
 * (nếu dùng đồng hồ thật, mỗi lần miss tốn 40ms làm mọi khách khác cũng hết TTL → miss dây chuyền).
 */
public final class OrderQuoteEndpoint {

    public record Customer(String id, String tier) {
    }

    /** Cache khách hàng: TTL ngắn → một phần nhỏ request phải gọi customer-service (40ms). */
    private final Map<String, Long> cachedAtVirtualMs = new ConcurrentHashMap<>();
    private final AtomicLong virtualClockMs = new AtomicLong();
    private final long ttlMillis;
    private final long downstreamNanos;
    private final boolean fastRender;
    private final AtomicLong downstreamCalls = new AtomicLong();

    public OrderQuoteEndpoint(long ttlMillis, long downstreamMillis, boolean fastRender) {
        this.ttlMillis = ttlMillis;
        this.downstreamNanos = downstreamMillis * 1_000_000L;
        this.fastRender = fastRender;
    }

    public String handle(String customerId, String sku, StageTimer t) {
        long now = virtualClockMs.incrementAndGet();      // request đến sau request trước 1ms (ảo)
        long s = System.nanoTime();
        validate(customerId, sku);
        long a = System.nanoTime();
        Customer c = loadCustomer(customerId, now);
        long b = System.nanoTime();
        long price = price(c, sku);
        long d = System.nanoTime();
        String json = fastRender ? renderFast(c, sku, price) : render(c, sku, price);
        long e = System.nanoTime();
        t.record("validate", a - s);
        t.record("loadCustomer", b - a);
        t.record("price", d - b);
        t.record("render", e - d);
        t.recordTotal(e - s);
        return json;
    }

    public long downstreamCalls() {
        return downstreamCalls.get();
    }

    static void validate(String customerId, String sku) {
        if (customerId == null || customerId.isBlank() || !sku.startsWith("SKU-")) {
            throw new IllegalArgumentException("bad request");
        }
    }

    Customer loadCustomer(String id, long nowMs) {
        Long at = cachedAtVirtualMs.get(id);
        if (at == null || nowMs - at > ttlMillis) {
            downstreamCalls.incrementAndGet();
            sleepNanos(downstreamNanos);           // gọi customer-service qua mạng
            cachedAtVirtualMs.put(id, nowMs);
        }
        return new Customer(id, Math.floorMod(id.hashCode(), 3) == 0 ? "GOLD" : "STANDARD");
    }

    /** Tính giá: CPU thuần (giảm giá theo bậc, thuế, làm tròn) — cỡ vài chục µs. */
    static long price(Customer c, String sku) {
        long h = sku.hashCode();
        for (int i = 0; i < 40_000; i++) {
            h = h * 31 + (i ^ (h >>> 7));
        }
        long base = 100_000 + Math.floorMod(h, 50_000);
        return "GOLD".equals(c.tier()) ? base * 90 / 100 : base;
    }

    /** "Nghi phạm" của team: render JSON thủ công bằng String.format. */
    static String render(Customer c, String sku, long price) {
        return String.format("{\"customer\":\"%s\",\"tier\":\"%s\",\"sku\":\"%s\",\"price\":%d}",
                c.id(), c.tier(), sku, price);
    }

    /** Bản "tối ưu" render nhanh gấp nhiều lần — xem nó cứu được bao nhiêu. */
    static String renderFast(Customer c, String sku, long price) {
        return new StringBuilder(96).append("{\"customer\":\"").append(c.id())
                .append("\",\"tier\":\"").append(c.tier()).append("\",\"sku\":\"").append(sku)
                .append("\",\"price\":").append(price).append('}').toString();
    }

    static void sleepNanos(long nanos) {
        long end = System.nanoTime() + nanos;
        while (System.nanoTime() < end) {
            LockSupport.parkNanos(Math.max(1, end - System.nanoTime()));
        }
    }

    public static String randomCustomer(int customers) {
        return "C" + ThreadLocalRandom.current().nextInt(customers);
    }
}
