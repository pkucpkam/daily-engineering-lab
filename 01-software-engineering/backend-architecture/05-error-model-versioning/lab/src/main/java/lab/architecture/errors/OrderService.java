package lab.architecture.errors;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** In-memory, đủ để sinh ra từng loại lỗi: không tìm thấy, vi phạm nghiệp vụ, phụ thuộc chết, bug. */
@Service
public class OrderService {

    record Product(long unitPrice, String currency) {
    }

    static final String SEEDED_USD_ORDER = "ord_usd_000";

    private final Map<String, Product> catalog = Map.of(
            "SKU-1", new Product(120_000, "VND"),
            "SKU-2", new Product(45_000, "VND"),
            "CRASH", new Product(1, "VND"));        // fault injection: gây bug "không lường trước"
    private final Map<String, Integer> stock = new ConcurrentHashMap<>();
    private final Map<String, Order> orders = new ConcurrentHashMap<>();
    private final AtomicInteger seq = new AtomicInteger();
    private volatile boolean pricingAvailable = true;

    public OrderService() {
        reset();
    }

    public final void reset() {
        stock.clear();
        stock.putAll(Map.of("SKU-1", 10, "SKU-2", 3, "CRASH", 1_000));
        orders.clear();
        seq.set(0);
        pricingAvailable = true;
        // Một đơn cũ bằng USD — v1 (chỉ có "amount" VND) không biểu diễn được
        orders.put(SEEDED_USD_ORDER, new Order(SEEDED_USD_ORDER, "c-global",
                List.of(new OrderLine("SKU-1", 1)), new Money(1999, "USD"), OrderStatus.PAID, Instant.EPOCH));
    }

    public void setPricingAvailable(boolean available) {
        this.pricingAvailable = available;
    }

    public Order get(String id) {
        Order o = orders.get(id);
        if (o == null) throw new OrderNotFoundException(id);
        return o;
    }

    public Order place(CreateOrderRequest req) {
        if (!pricingAvailable) throw new DependencyUnavailableException("pricing-service", 30);
        long total = 0;
        for (OrderLine line : req.lines()) {
            Product p = catalog.get(line.sku());
            if (p == null) throw new UnknownProductException(line.sku());
            if ("CRASH".equals(line.sku())) {
                // Chi tiết nội bộ kiểu này KHÔNG được lọt ra response
                throw new IllegalStateException("price_rules cache corrupted at lab.architecture.errors.OrderService, "
                        + "jdbc:postgresql://10.0.3.7:5432/pricing user=pricing_rw");
            }
            int available = stock.getOrDefault(line.sku(), 0);
            if (available < line.quantity()) throw new InsufficientStockException(line.sku(), line.quantity(), available);
            total += p.unitPrice() * line.quantity();
        }
        req.lines().forEach(l -> stock.merge(l.sku(), -l.quantity(), Integer::sum));
        String id = "ord_%06d".formatted(seq.incrementAndGet());
        Order o = new Order(id, req.customerId(), List.copyOf(req.lines()), new Money(total, "VND"),
                OrderStatus.PLACED, Instant.now());
        orders.put(id, o);
        return o;
    }
}
