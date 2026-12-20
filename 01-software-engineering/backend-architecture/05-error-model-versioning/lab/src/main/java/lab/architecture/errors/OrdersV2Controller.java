package lab.architecture.errors;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/v2/orders")
public class OrdersV2Controller {

    private final OrderService service;

    public OrdersV2Controller(OrderService service) {
        this.service = service;
    }

    public record OrderPage(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<OrderV2> items,
                            String nextCursor) {
    }

    @GetMapping("/{id}")
    public OrderV2 get(@PathVariable String id) {
        return OrderV2.from(service.get(id));
    }

    @ApiResponse(responseCode = "201", description = "Đã tạo")
    @PostMapping
    public ResponseEntity<OrderV2> create(@Valid @RequestBody CreateOrderRequest req) {
        Order o = service.place(req);
        return ResponseEntity.created(URI.create("/v2/orders/" + o.id())).body(OrderV2.from(o));
    }

    /**
     * Constraint đặt thẳng trên tham số: từ Spring 6.1, MVC tự kiểm tra (built-in method validation)
     * và ném HandlerMethodValidationException — không cần @Validated trên class.
     */
    @GetMapping
    public OrderPage list(@RequestParam(defaultValue = "20") @Min(value = 1, message = "limit tối thiểu 1")
                          @Max(value = 100, message = "limit tối đa 100") int limit,
                          @RequestParam(required = false) String cursor) {
        return new OrderPage(List.of(), null);      // phân trang đã học ở ARCH-04 — ở đây chỉ cần validation
    }
}
