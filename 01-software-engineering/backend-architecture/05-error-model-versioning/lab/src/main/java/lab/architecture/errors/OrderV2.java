package lab.architecture.errors;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** Hợp đồng v2: tiền có tiền tệ (Money), có chi tiết dòng hàng. */
public record OrderV2(@Schema(requiredMode = REQUIRED) String id,
                      @Schema(requiredMode = REQUIRED) String customerId,
                      @Schema(requiredMode = REQUIRED) Money total,
                      @Schema(requiredMode = REQUIRED) List<OrderLine> lines,
                      @Schema(requiredMode = REQUIRED) OrderStatus status) {

    public static OrderV2 from(Order o) {
        return new OrderV2(o.id(), o.customerId(), o.total(), o.lines(), o.status());
    }
}
