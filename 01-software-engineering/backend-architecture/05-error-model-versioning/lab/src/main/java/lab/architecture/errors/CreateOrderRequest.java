package lab.architecture.errors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateOrderRequest(
        @NotBlank(message = "customerId không được để trống")
        @Size(max = 40, message = "customerId tối đa 40 ký tự") String customerId,

        // @Valid trên phần tử: không có nó, constraint bên trong OrderLine KHÔNG được kiểm tra
        @NotEmpty(message = "đơn phải có ít nhất 1 dòng")
        @Size(max = 50, message = "tối đa 50 dòng") List<@Valid OrderLine> lines,

        // Tùy chọn: null hợp lệ; nếu có thì phải đúng định dạng
        @Pattern(regexp = "[A-Z0-9]{4,12}", message = "couponCode gồm 4–12 ký tự A-Z, 0-9") String couponCode) {
}
