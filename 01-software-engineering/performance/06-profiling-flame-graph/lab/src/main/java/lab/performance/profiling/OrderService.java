package lab.performance.profiling;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.concurrent.locks.LockSupport;
import java.util.regex.Pattern;

/**
 * Xử lý một đơn hàng: validate (regex) → serialize (Jackson) → ghi audit.
 * Ba vấn đề hiệu năng cài sẵn, mỗi cái hiện trên MỘT loại profile khác nhau:
 *  1. regex compile lại mỗi lần (String.matches)       → CPU profile + allocation profile
 *  2. new ObjectMapper() mỗi request                    → CPU profile + allocation profile
 *  3. ghi audit giữ một lock toàn cục trong lúc "I/O"   → CHỈ thấy trên wall-clock profile (thread không chạy CPU)
 */
public final class OrderService {

    public record Line(String sku, int qty, long unitPrice) {
    }

    public record Order(String id, String customerEmail, List<Line> lines, String note) {
    }

    public record Options(boolean precompiledRegex, boolean sharedMapper, boolean lockFreeAudit) {
        public static final Options SLOW = new Options(false, false, false);
        public static final Options FIXED = new Options(true, true, true);
    }

    static final String EMAIL_REGEX = "^[\\w.+-]+@([\\w-]+\\.)+[a-zA-Z]{2,}$";
    static final String SKU_REGEX = "^[A-Z]{3}-\\d{4,8}$";
    private static final Pattern EMAIL = Pattern.compile(EMAIL_REGEX);
    private static final Pattern SKU = Pattern.compile(SKU_REGEX);
    private static final ObjectMapper MAPPER = new ObjectMapper();   // thread-safe sau khi cấu hình xong
    private static final Object AUDIT_LOCK = new Object();

    private final Options opt;
    private final long auditIoNanos;

    public OrderService(Options opt, long auditIoMicros) {
        this.opt = opt;
        this.auditIoNanos = auditIoMicros * 1_000;
    }

    public String handle(Order o) {
        validate(o);
        String json = toJson(o);
        audit(o.id(), json.length());
        return json;
    }

    void validate(Order o) {
        boolean ok = opt.precompiledRegex()
                ? EMAIL.matcher(o.customerEmail()).matches()
                : o.customerEmail().matches(EMAIL_REGEX);           // ❌ Pattern.compile mỗi lần gọi
        for (Line l : o.lines()) {
            ok &= opt.precompiledRegex()
                    ? SKU.matcher(l.sku()).matches()
                    : l.sku().matches(SKU_REGEX);
        }
        if (!ok) throw new IllegalArgumentException("invalid order " + o.id());
    }

    String toJson(Order o) {
        try {
            ObjectMapper m = opt.sharedMapper() ? MAPPER : new ObjectMapper();   // ❌ dựng lại cả bộ máy introspection
            return m.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    void audit(String id, int size) {
        if (opt.lockFreeAudit()) {
            LockSupport.parkNanos(auditIoNanos);                     // vẫn chờ I/O, nhưng song song
            return;
        }
        synchronized (AUDIT_LOCK) {                                  // ❌ I/O trong vùng khóa toàn cục
            LockSupport.parkNanos(auditIoNanos);
        }
    }

    public static Order sampleOrder(int i) {
        return new Order("ORD-" + i, "customer" + (i % 997) + "@shop.example.com",
                List.of(new Line("ABC-" + (1000 + i % 9000), 1 + i % 3, 125_000),
                        new Line("XYZ-" + (20000 + i % 70000), 2, 49_000),
                        new Line("QWE-" + (300000 + i % 600000), 1, 10_000)),
                "giao giờ hành chính");
    }
}
