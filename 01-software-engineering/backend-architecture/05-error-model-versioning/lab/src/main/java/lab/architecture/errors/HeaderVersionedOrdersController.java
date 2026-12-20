package lab.architecture.errors;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Header versioning: cùng URI /orders/{id}, phiên bản chọn bằng header API-Version.
 * Không có header → v1 (phiên bản cũ nhất còn hỗ trợ) để client cũ không gửi header vẫn chạy.
 * Phiên bản lạ → 400 kèm danh sách phiên bản hỗ trợ (thay vì 404 khó hiểu).
 * Vary: API-Version — bắt buộc, nếu không cache/CDN có thể trả biểu diễn v1 cho client v2.
 */
@RestController
public class HeaderVersionedOrdersController {

    private final OrderService service;

    public HeaderVersionedOrdersController(OrderService service) {
        this.service = service;
    }

    @GetMapping("/orders/{id}")
    public ResponseEntity<Object> get(@PathVariable String id,
                                      @Parameter(in = ParameterIn.HEADER, description = "1 (mặc định) hoặc 2")
                                      @RequestHeader(value = OrdersApi.VERSION_HEADER, defaultValue = "1") String version) {
        String v = version.trim();
        // Kiểm tra phiên bản TRƯỚC khi chạm dữ liệu: lỗi của request được báo trước lỗi của tài nguyên
        if (!OrdersApi.SUPPORTED_VERSIONS.contains(v)) {
            throw new UnsupportedApiVersionException(v, OrdersApi.SUPPORTED_VERSIONS,
                    "API-Version '" + v + "' không được hỗ trợ");
        }
        Order o = service.get(id);
        if (v.equals("1")) {
            return ResponseEntity.ok().headers(OrdersV1Controller.deprecationHeaders())
                    .header("Vary", OrdersApi.VERSION_HEADER).body(OrderV1.from(o));
        }
        return ResponseEntity.ok().header("Vary", OrdersApi.VERSION_HEADER).body(OrderV2.from(o));
    }
}
