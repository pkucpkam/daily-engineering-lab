package lab.architecture.errors;

import java.time.Instant;
import java.util.List;

/**
 * Mô hình nội bộ (canonical) — KHÔNG trả thẳng ra API. Mỗi phiên bản API là một "view" chiếu từ đây
 * (OrderV1, OrderV2): đổi cấu trúc nội bộ không làm vỡ hợp đồng, và nhiều phiên bản cùng tồn tại được.
 */
public record Order(String id, String customerId, List<OrderLine> lines, Money total, OrderStatus status,
                    Instant createdAt) {
}
