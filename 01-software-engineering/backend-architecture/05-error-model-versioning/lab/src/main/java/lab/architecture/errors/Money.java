package lab.architecture.errors;

import io.swagger.v3.oas.annotations.media.Schema;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** Tiền = số nguyên đơn vị nhỏ nhất + mã tiền tệ ISO 4217. Không dùng double. */
public record Money(@Schema(requiredMode = REQUIRED) long amount,
                    @Schema(requiredMode = REQUIRED) String currency) {
}
