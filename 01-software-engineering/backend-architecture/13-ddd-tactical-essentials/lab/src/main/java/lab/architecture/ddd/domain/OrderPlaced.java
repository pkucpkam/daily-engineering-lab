package lab.architecture.ddd.domain;

import java.util.Map;

/** Domain event: việc ĐÃ xảy ra, thì quá khứ, chỉ mang dữ liệu bất biến. */
public record OrderPlaced(OrderId orderId, Map<Sku, Integer> quantities, Money total) {
    public OrderPlaced { quantities = Map.copyOf(quantities); }
}
