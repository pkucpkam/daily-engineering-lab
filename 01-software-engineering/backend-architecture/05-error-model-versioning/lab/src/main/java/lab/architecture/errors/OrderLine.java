package lab.architecture.errors;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/**
 * Message đặt tường minh để output không phụ thuộc Locale của JVM.
 * Client KHÔNG được parse message — dùng "code" (tên constraint) trong Problem Details.
 */
public record OrderLine(
        @Schema(requiredMode = REQUIRED)
        @NotBlank(message = "sku không được để trống") String sku,
        @Schema(requiredMode = REQUIRED)
        @Positive(message = "quantity phải > 0") @Max(value = 100, message = "quantity tối đa 100") int quantity) {
}
