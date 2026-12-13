package lab.architecture.autoconfig.audit;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Cấu hình của starter, đọc từ application.properties với tiền tố "lab.audit".
 * Record + constructor binding (Spring Boot 3): bất biến, giá trị mặc định đặt ở compact constructor.
 */
@ConfigurationProperties(prefix = "lab.audit")
public record AuditProperties(boolean enabled, Sink sink, String application, List<String> maskFields) {

    // FILE: dùng ở bài E7. Enum làm binding chặt: giá trị lạ (vd "kafka") → app không khởi động, báo lỗi bind rõ ràng.
    public enum Sink { LOG, MEMORY, FILE }

    public AuditProperties {
        if (sink == null) sink = Sink.LOG;
        if (application == null) application = "app";
        maskFields = maskFields == null ? List.of() : List.copyOf(maskFields);
    }
}
