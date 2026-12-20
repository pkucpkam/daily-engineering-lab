package lab.architecture.errors;

import io.swagger.v3.oas.annotations.media.Schema;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/**
 * Hợp đồng v1 (đã phát hành, đang deprecated): tiền là một số nguyên VND, không có tiền tệ.
 * Khi cần hỗ trợ USD, KHÔNG thể đổi kiểu "amount" tại chỗ — đó là breaking change → ra v2.
 * requiredMode = REQUIRED: hợp đồng hứa trường LUÔN có trong response — client được phép dựa vào.
 */
public record OrderV1(@Schema(requiredMode = REQUIRED) String id,
                      @Schema(requiredMode = REQUIRED) String customerId,
                      @Schema(requiredMode = REQUIRED) long amount,
                      @Schema(requiredMode = REQUIRED) OrderStatus status) {

    public static OrderV1 from(Order o) {
        if (!"VND".equals(o.total().currency())) {
            // v1 không biểu diễn được tiền tệ khác. Trả "amount": 1999 cho đơn 19,99 USD = số SAI âm thầm,
            // tệ hơn nhiều so với một lỗi rõ ràng chỉ đường sang v2.
            throw new NotRepresentableException(o.id(), "1", "/v2/orders/" + o.id());
        }
        return new OrderV1(o.id(), o.customerId(), o.total().amount(), o.status());
    }
}
