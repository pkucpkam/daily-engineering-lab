package lab.architecture.restapi;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

public record CreateOrderRequest(@NotBlank String customerId, @Positive long amount, String note) {
}
