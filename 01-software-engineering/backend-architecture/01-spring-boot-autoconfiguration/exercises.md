# ARCH-01 · Bài tập — Spring Boot auto-configuration

> Làm theo thứ tự. **Đừng mở [`solutions.md`](./solutions.md) trước khi tự làm xong.**
> Mỗi bài ghi rõ: Mục tiêu · Đầu vào · Yêu cầu · Tiêu chí đạt.

---

## Level 1 — Hiểu khái niệm

### E1. Đọc điều kiện
- **Mục tiêu:** đọc được một auto-config và dự đoán khi nào nó áp dụng.
- **Đầu vào:**
  ```java
  @AutoConfiguration(after = DataSourceAutoConfiguration.class)
  @ConditionalOnClass({ JdbcTemplate.class, DataSource.class })
  @ConditionalOnSingleCandidate(DataSource.class)
  public class JdbcTemplateAutoConfiguration {
      @Bean @Primary @ConditionalOnMissingBean(JdbcOperations.class)
      JdbcTemplate jdbcTemplate(DataSource ds) { return new JdbcTemplate(ds); }
  }
  ```
  (đơn giản hóa từ Spring Boot)
- **Yêu cầu:** với mỗi tình huống, có bean `JdbcTemplate` tự động không? Vì sao?
  1. Có `spring-jdbc`, có 1 DataSource.
  2. Có `spring-jdbc`, có 2 DataSource, không cái nào `@Primary`.
  3. Có `spring-jdbc`, 2 DataSource, một cái `@Primary`.
  4. Bạn đã khai báo `@Bean NamedParameterJdbcTemplate` (lớp này implement `NamedParameterJdbcOperations`, **không** implement `JdbcOperations`).
  5. Không có `spring-jdbc` trên classpath.
  6. Vì sao cần `after = DataSourceAutoConfiguration.class`?
- **Tiêu chí đạt:** 6/6 đúng kèm lý do.

### E2. `matchIfMissing`
- **Mục tiêu:** hiểu mặc định bật/tắt.
- **Đầu vào:** `@ConditionalOnProperty(prefix = "acme.export", name = "enabled", havingValue = "true", matchIfMissing = X)`.
- **Yêu cầu:** điền bảng khớp/không khớp cho `X = true` và `X = false`, với các giá trị property: không khai báo; `true`; `false`; `yes`; `TRUE`. Tính năng "đẩy dữ liệu sang hệ thống đối tác" nên chọn `X` nào?
- **Tiêu chí đạt:** bảng đúng (lưu ý so sánh `havingValue` không phân biệt hoa thường); lựa chọn có lý do.

### E3. Boot 2 → Boot 3
- **Mục tiêu:** nhận diện lỗi nâng cấp im lặng.
- **Đầu vào:** starter nội bộ có file `META-INF/spring.factories`:
  ```properties
  org.springframework.boot.autoconfigure.EnableAutoConfiguration=com.acme.audit.AuditAutoConfiguration
  org.springframework.context.ApplicationListener=com.acme.audit.StartupBanner
  ```
- **Yêu cầu:** sau khi nâng lên Boot 3.x, dòng nào còn tác dụng, dòng nào không? Sửa thế nào? Làm sao phát hiện bằng test thay vì chờ production?
- **Tiêu chí đạt:** chỉ ra đúng dòng bị bỏ qua; nội dung file mới; một test cụ thể.

### E4. Đọc condition report
- **Mục tiêu:** dùng report để trả lời "vì sao".
- **Đầu vào:**
  ```text
  Negative matches:
     RedisAutoConfiguration:
        Did not match:
           - @ConditionalOnClass did not find required class 'org.springframework.data.redis.core.RedisOperations'
     DataSourceTransactionManagerAutoConfiguration.JdbcTransactionManagerConfiguration:
        Did not match:
           - @ConditionalOnSingleCandidate (types: javax.sql.DataSource; SearchStrategy: all) found beans 'ordersDs', 'reportingDs'
     JacksonAutoConfiguration.JacksonObjectMapperConfiguration#jacksonObjectMapper:
        Did not match:
           - @ConditionalOnMissingBean (types: com.fasterxml.jackson.databind.ObjectMapper; SearchStrategy: all) found beans of type 'com.fasterxml.jackson.databind.ObjectMapper' objectMapper
  ```
- **Yêu cầu:** với mỗi mục, giải thích bằng một câu và nêu hậu quả thực tế (nếu có) cho ứng dụng.
- **Tiêu chí đạt:** chỉ ra được hậu quả của mục 2 (`@Transactional`) và mục 3 (định dạng JSON).

---

## Level 2 — Áp dụng

### E5. Chạy lab và thay đổi quyết định
- **Mục tiêu:** điều khiển auto-config chỉ bằng property.
- **Đầu vào:** [lab/](./lab/README.md).
- **Yêu cầu:** chạy `DemoApplication` với từng bộ tham số sau, ghi lại `AuditService`/sink/DataSource URL **trước khi chạy** (dự đoán) và **sau khi chạy**:
  1. không tham số
  2. `--lab.audit.sink=memory`
  3. `--lab.audit.enabled=false`
  4. `--spring.datasource.url=jdbc:h2:mem:orders`
  5. `--spring.autoconfigure.exclude=lab.architecture.autoconfig.audit.AuditAutoConfiguration`
  6. `--debug` → tìm `AuditAutoConfiguration` trong report.
- **Tiêu chí đạt:** bảng dự đoán/kết quả; giải thích mọi chỗ dự đoán sai.

### E6. Override DataSource đúng cách
- **Mục tiêu:** nắm thứ tự ưu tiên override.
- **Đầu vào:** cần Hikari với `maximumPoolSize = 5` và `poolName = "orders-pool"`, URL vẫn lấy từ `spring.datasource.url`.
- **Yêu cầu:** viết test `ApplicationContextRunner` cho ba cách: (1) chỉ property; (2) bean riêng **tái dùng `DataSourceProperties`**; (3) exclude auto-config `AuditAutoConfiguration` bằng property. Cách nào bạn chọn cho production? Vì sao (3) không chạy được với `AutoConfigurations.of(...)`?
- **Tiêu chí đạt:** 3 test xanh; giải thích về `AutoConfigurationImportSelector`.

### E7. Mở rộng starter
- **Mục tiêu:** thêm một tính năng theo đúng quy tắc starter.
- **Đầu vào:** `AuditAutoConfiguration` trong lab.
- **Yêu cầu:** thêm sink thứ ba `FileAuditSink` (ghi file), bật bằng `lab.audit.sink=file` và `lab.audit.file=/path`. Yêu cầu: (a) người dùng tự khai báo `AuditSink` vẫn thắng; (b) `sink=file` mà thiếu `lab.audit.file` → app **không khởi động** với thông báo rõ ràng; (c) viết test cho cả (a) và (b).
- **Tiêu chí đạt:** test xanh; thông báo lỗi chỉ ra property thiếu.

---

## Level 3 — Tình huống thực tế

### E8. "Thêm một dependency, production sập"
- **Mục tiêu:** điều tra và phòng ngừa sự cố do auto-config.
- **Đầu vào:**
  - Team thêm thư viện nội bộ `acme-reporting-client` (để gọi API báo cáo). Deploy lên K8s: pod liên tục restart.
  - Log: `HealthEndpoint ... redis: DOWN ... Unable to connect to localhost:6379`. Liveness probe gọi `/actuator/health`.
  - `mvn dependency:tree` cho thấy `acme-reporting-client → spring-boot-starter-data-redis`.
  - App không dùng Redis.
- **Yêu cầu:**
  1. Giải thích chuỗi nhân quả từ dependency tới pod restart (mỗi mắt xích nêu cơ chế).
  2. Ba cách sửa ngắn hạn, xếp theo mức độ "đúng".
  3. Đề xuất sửa cho team viết `acme-reporting-client` (thư viện) và cho cấu hình probe.
  4. Một kiểm tra trong CI để phát hiện auto-config ngoài ý muốn trước khi deploy.
- **Tiêu chí đạt:** chuỗi nhân quả đủ mắt xích (dependency → OnClass → bean Redis → health indicator → probe); cách sửa có cả phía thư viện và phía vận hành.

---

## 🏆 Challenge (tùy chọn)

- Tách lab thành 2 module Maven đúng chuẩn: `audit-spring-boot-autoconfigure` và `audit-spring-boot-starter`, cộng một module `demo-app` chỉ phụ thuộc vào starter. Thêm `spring-boot-configuration-processor` và kiểm tra file `META-INF/spring-configuration-metadata.json` được sinh ra; IntelliJ có gợi ý `lab.audit.*` không?
- Đo thời gian khởi động `DemoApplication` với và không có `spring.main.lazy-initialization=true`, và với `--spring.autoconfigure.exclude` cho JDBC. Chênh lệch bao nhiêu ms? Có đáng không?

---
➡️ Đáp án: [solutions.md](./solutions.md)
