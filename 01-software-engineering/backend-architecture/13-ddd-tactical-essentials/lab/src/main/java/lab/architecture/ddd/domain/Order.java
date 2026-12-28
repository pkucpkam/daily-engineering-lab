package lab.architecture.ddd.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Aggregate root. Bất biến phải đúng sau MỌI method: tổng = tổng các dòng, không vượt hạn mức,
 * đơn đã đặt thì không sửa. Bên ngoài chỉ chạm được vào aggregate qua các method này.
 */
public class Order {
    public static final Money LIMIT = Money.vnd(100_000_000);

    private enum Status { DRAFT, PLACED }

    private record Line(Money unitPrice, int quantity) {
        Money subtotal() { return unitPrice.times(quantity); }
    }

    private final OrderId id;
    private final Map<Sku, Line> lines = new LinkedHashMap<>();
    private final List<Object> events = new ArrayList<>();
    private Status status = Status.DRAFT;

    public Order(OrderId id) { this.id = id; }

    public void addLine(Sku sku, Money unitPrice, int quantity) {
        requireDraft();
        if (quantity <= 0) throw new IllegalArgumentException("số lượng phải dương");
        if (lines.containsKey(sku)) throw new IllegalArgumentException("trùng mã hàng " + sku.value());
        Line line = new Line(unitPrice, quantity);
        if (total().plus(line.subtotal()).isGreaterThan(LIMIT)) throw new IllegalStateException("vượt hạn mức đơn");
        lines.put(sku, line);
    }

    public void place() {
        requireDraft();
        if (lines.isEmpty()) throw new IllegalStateException("đơn rỗng");
        status = Status.PLACED;
        Map<Sku, Integer> quantities = new LinkedHashMap<>();
        lines.forEach((sku, line) -> quantities.put(sku, line.quantity()));
        events.add(new OrderPlaced(id, quantities, total()));
    }

    /** Luôn tính từ các dòng nên không bao giờ lệch. */
    public Money total() { return lines.values().stream().map(Line::subtotal).reduce(Money.vnd(0), Money::plus); }

    public OrderId id() { return id; }

    /** Application service lấy event ra để ghi cùng transaction với aggregate (outbox). */
    public List<Object> pullEvents() {
        List<Object> pulled = List.copyOf(events);
        events.clear();
        return pulled;
    }

    private void requireDraft() {
        if (status != Status.DRAFT) throw new IllegalStateException("đơn đã đặt, không sửa được");
    }
}
