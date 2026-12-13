package lab.architecture.restapi;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping
public class OrdersController {

    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    public static final String MERGE_PATCH = "application/merge-patch+json";
    private static final Set<String> PATCHABLE = Set.of("note");

    private final OrderStore store;
    private final PaymentGateway payments;
    private final IdempotencyStore idempotency;
    private final ObjectMapper json;

    public OrdersController(OrderStore store, PaymentGateway payments, IdempotencyStore idempotency, ObjectMapper json) {
        this.store = store;
        this.payments = payments;
        this.idempotency = idempotency;
        this.json = json;
    }

    public record Page(List<Order> items, String nextCursor) {
    }

    // ---------------------------------------------------------------- POST /orders (không idempotent tự nhiên)
    @PostMapping("/orders")
    public ResponseEntity<?> create(@RequestHeader(value = IDEMPOTENCY_KEY, required = false) String key,
                                    @Valid @RequestBody CreateOrderRequest req) {
        if (key == null) {
            return created(placeOrder(req));                 // ❗ client retry → đơn trùng, trừ tiền 2 lần
        }
        String hash = hash(req);
        IdempotencyStore.Entry existing = idempotency.begin(key, hash);
        if (existing != null) {
            if (!existing.requestHash().equals(hash)) {
                return problem(HttpStatus.UNPROCESSABLE_ENTITY, "Idempotency-Key đã được dùng với nội dung request khác");
            }
            if (existing.state() == IdempotencyStore.State.IN_PROGRESS) {
                return problem(HttpStatus.CONFLICT, "Request với Idempotency-Key này đang được xử lý, thử lại sau");
            }
            return ResponseEntity.status(existing.status())          // phát lại đúng response cũ
                    .header("Idempotent-Replayed", "true")
                    .location(URI.create(existing.location()))
                    .body(existing.body());
        }
        try {
            Order o = placeOrder(req);
            idempotency.complete(key, hash, 201, o, "/orders/" + o.id());
            return created(o);
        } catch (RuntimeException e) {
            idempotency.abandon(key);                        // lỗi hệ thống: cho phép retry
            throw e;
        }
    }

    private Order placeOrder(CreateOrderRequest req) {
        payments.charge(req.customerId(), req.amount());
        return store.create(req);
    }

    private static ResponseEntity<Order> created(Order o) {
        return ResponseEntity.created(URI.create("/orders/" + o.id())).body(o);
    }

    // ---------------------------------------------------------------- GET
    @GetMapping("/orders/{id}")
    public ResponseEntity<?> get(@PathVariable String id) {
        return store.find(id).<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> problem(HttpStatus.NOT_FOUND, "Không có order " + id));
    }

    /** Cursor pagination: ?limit=20&cursor=<opaque>. */
    @GetMapping("/orders")
    public Page list(@RequestParam(defaultValue = "20") int limit, @RequestParam(required = false) String cursor) {
        int n = Math.min(Math.max(limit, 1), 100);                    // luôn có giới hạn trên
        Instant after = null;
        String afterId = null;
        if (cursor != null) {
            String[] parts = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split("\\|");
            after = Instant.ofEpochMilli(Long.parseLong(parts[0]));
            afterId = parts[1];
        }
        List<Order> items = store.pageAfter(after, afterId, n);
        String next = items.size() < n ? null : encodeCursor(items.get(items.size() - 1));
        return new Page(items, next);
    }

    /** Offset pagination để so sánh: ?offset=40&limit=20. */
    @GetMapping("/legacy/orders")
    public List<Order> listByOffset(@RequestParam(defaultValue = "0") int offset, @RequestParam(defaultValue = "20") int limit) {
        return store.pageByOffset(offset, Math.min(limit, 100));
    }

    static String encodeCursor(Order last) {
        String raw = last.createdAt().toEpochMilli() + "|" + last.id();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    // ---------------------------------------------------------------- PATCH (JSON Merge Patch, RFC 7396)
    @PatchMapping(value = "/orders/{id}", consumes = MERGE_PATCH)
    public ResponseEntity<?> patch(@PathVariable String id, @RequestBody Map<String, Object> patch) {
        Order o = store.find(id).orElse(null);
        if (o == null) return problem(HttpStatus.NOT_FOUND, "Không có order " + id);
        for (String field : patch.keySet()) {
            if (!PATCHABLE.contains(field)) {
                return problem(HttpStatus.BAD_REQUEST, "Trường '" + field + "' không sửa được bằng PATCH");
            }
        }
        if (patch.containsKey("note")) {
            o = o.withNote((String) patch.get("note"));              // null trong merge patch = xóa giá trị
        }
        return ResponseEntity.ok(store.replace(o));
    }

    // ---------------------------------------------------------------- hành động: POST sub-resource
    /** Hủy đơn — idempotent về kết quả: hủy lần 2 vẫn trả 200 với trạng thái CANCELLED. */
    @PostMapping("/orders/{id}/cancellation")
    public ResponseEntity<?> cancel(@PathVariable String id) {
        Order o = store.find(id).orElse(null);
        if (o == null) return problem(HttpStatus.NOT_FOUND, "Không có order " + id);
        if (o.status().equals("SHIPPED")) return problem(HttpStatus.CONFLICT, "Đơn đã giao, không hủy được");
        return ResponseEntity.ok(store.replace(o.withStatus("CANCELLED")));
    }

    // ---------------------------------------------------------------- tiện ích
    private String hash(CreateOrderRequest req) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(req));
            return HexFormat.of().formatHex(d);
        } catch (JsonProcessingException | java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static ResponseEntity<ProblemDetail> problem(HttpStatus status, String detail) {
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detail));
    }
}
