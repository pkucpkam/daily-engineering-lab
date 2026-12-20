package lab.architecture.errors;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * URI versioning — v1, đã deprecated. Vẫn chạy đầy đủ cho tới ngày Sunset, nhưng mọi response
 * mang header báo cho client (và cho dashboard của chính ta) biết phải chuyển sang v2.
 */
@RestController
@RequestMapping("/v1/orders")
public class OrdersV1Controller {

    private final OrderService service;

    public OrdersV1Controller(OrderService service) {
        this.service = service;
    }

    static HttpHeaders deprecationHeaders() {
        HttpHeaders h = new HttpHeaders();
        h.set("Deprecation", OrdersApi.V1_DEPRECATION);                 // RFC 9745
        h.set("Sunset", OrdersApi.V1_SUNSET);                           // RFC 8594
        h.add(HttpHeaders.LINK, "</v2/orders>; rel=\"successor-version\"");
        return h;
    }

    @Operation(deprecated = true, summary = "Lấy đơn (v1 — dùng /v2/orders/{id})")
    @GetMapping("/{id}")
    public ResponseEntity<OrderV1> get(@PathVariable String id) {
        return ResponseEntity.ok().headers(deprecationHeaders()).body(OrderV1.from(service.get(id)));
    }

    @Operation(deprecated = true, summary = "Tạo đơn (v1 — dùng POST /v2/orders)")
    @ApiResponse(responseCode = "201", description = "Đã tạo")
    @PostMapping
    public ResponseEntity<OrderV1> create(@Valid @RequestBody CreateOrderRequest req) {
        Order o = service.place(req);
        return ResponseEntity.created(URI.create("/v1/orders/" + o.id())).headers(deprecationHeaders())
                .body(OrderV1.from(o));
    }
}
