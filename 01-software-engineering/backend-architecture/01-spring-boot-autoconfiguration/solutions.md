# ARCH-01 · Đáp án — Spring Boot auto-configuration

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

1. **Có.** Đủ class, đúng 1 DataSource, chưa có `JdbcOperations`.
2. **Không.** `@ConditionalOnSingleCandidate` thất bại khi có 2 ứng viên mà không cái nào `@Primary` — cả class auto-config bị bỏ qua (report: `found beans 'a', 'b'`).
3. **Có**, dùng DataSource `@Primary`. "Single candidate" = đúng một bean *hoặc* một bean primary.
4. **Có.** `@ConditionalOnMissingBean(JdbcOperations.class)` kiểm tra theo **kiểu** `JdbcOperations`; `NamedParameterJdbcTemplate` không implement interface đó (nó *bọc* một `JdbcTemplate`). Đây là lý do điều kiện nên ghi kiểu rõ ràng.
5. **Không.** `@ConditionalOnClass` thất bại; điều kiện mức class được đánh giá trước nên không `@Bean` nào bên trong được xét. (Thực tế Boot loại nó ngay ở bước lọc metadata, không cần nạp class.)
6. `@ConditionalOnSingleCandidate(DataSource.class)` phải được đánh giá **sau** khi `DataSourceAutoConfiguration` đã có cơ hội đăng ký DataSource; nếu không, lúc xét sẽ chưa có DataSource nào → không khớp. `after` bảo đảm thứ tự giữa các auto-config.
</details>

### E2
<details><summary>Xem đáp án</summary>

| Giá trị property | `matchIfMissing = true` | `matchIfMissing = false` |
| :--- | :---: | :---: |
| không khai báo | ✅ | ❌ |
| `true` | ✅ | ✅ |
| `false` | ❌ | ❌ |
| `yes` | ❌ | ❌ |
| `TRUE` | ✅ | ✅ |

`OnPropertyCondition` so sánh với `havingValue` **không phân biệt hoa thường**; `yes` khác `true` nên không khớp. (Nếu bỏ `havingValue`, mọi giá trị khác `false` đều khớp.)

Đẩy dữ liệu sang đối tác có side effect ra ngoài và có thể tốn tiền → **`matchIfMissing = false`** (opt-in): chỉ service nào khai báo `acme.export.enabled=true` mới bật. Mặc định an toàn quan trọng hơn tiện lợi.
</details>

### E3
<details><summary>Xem đáp án</summary>

- Dòng `EnableAutoConfiguration=...` **bị bỏ qua** trên Boot 3 → `AuditAutoConfiguration` không bao giờ được nạp, không có lỗi.
- Dòng `ApplicationListener=...` **vẫn hoạt động** — `spring.factories` vẫn dùng cho listener, initializer, `EnvironmentPostProcessor`, `FailureAnalyzer`…

Sửa: tạo `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` với nội dung
```text
com.acme.audit.AuditAutoConfiguration
```
xóa dòng `EnableAutoConfiguration` khỏi `spring.factories` và đổi `@Configuration` thành `@AutoConfiguration`.

Test phát hiện (trong module starter) — phải đi qua `@EnableAutoConfiguration` thật, **không** dùng `AutoConfigurations.of(...)` (vì nó nạp class trực tiếp, không đọc file đăng ký):
```java
@Configuration(proxyBeanMethods = false) @EnableAutoConfiguration
static class App { }

@Test void starterIsRegistered() {
    new ApplicationContextRunner().withUserConfiguration(App.class)
        .run(ctx -> assertThat(ctx).hasSingleBean(AuditService.class));
}
```
(Xem `way3_excludeTheAutoConfiguration` trong lời giải E6 — cùng kỹ thuật.)
</details>

### E4
<details><summary>Xem đáp án</summary>

1. **Redis** — jar Spring Data Redis không có trên classpath → không cấu hình Redis. Không có hậu quả; đúng như mong đợi nếu app không dùng Redis.
2. **Transaction manager** — có 2 DataSource (`ordersDs`, `reportingDs`) không cái nào `@Primary` → Boot **không** tạo `DataSourceTransactionManager`. Hậu quả: `@Transactional` lỗi lúc chạy `No qualifying bean of type 'TransactionManager'` (hoặc nếu có JPA, dùng transaction manager của JPA cho DataSource khác — còn nguy hiểm hơn). Sửa: `@Primary` cho DataSource chính và khai báo transaction manager riêng cho cái còn lại.
3. **ObjectMapper** — ứng dụng tự khai báo bean `objectMapper` → `ObjectMapper` của Boot lùi lại. Hậu quả: mọi `spring.jackson.*` và các module Boot đăng ký tự động (Java Time, Kotlin, ParameterNames…) **không áp dụng** — ví dụ `Instant`/`LocalDate` thành số/mảng thay vì chuỗi ISO, khác với trước. Sửa: xóa bean, dùng `Jackson2ObjectMapperBuilderCustomizer`.
</details>

### E5
<details><summary>Xem đáp án</summary>

**Kết quả của người soạn:**

| # | Tham số | AuditService / sink | DataSource |
| :--- | :--- | :--- | :--- |
| 1 | — | có, `LoggingAuditSink` | Hikari, `jdbc:h2:mem:<uuid>` |
| 2 | `--lab.audit.sink=memory` | có, `InMemoryAuditSink` | như 1 |
| 3 | `--lab.audit.enabled=false` | **không có** | như 1 |
| 4 | `--spring.datasource.url=jdbc:h2:mem:orders` | có, `LoggingAuditSink` | Hikari, `jdbc:h2:mem:orders` |
| 5 | `--spring.autoconfigure.exclude=...AuditAutoConfiguration` | **không có** | như 1 |
| 6 | `--debug` | Positive matches: `AuditAutoConfiguration` (OnClass + OnProperty matched); Negative: `#inMemoryAuditSink` (`did not find property 'sink'`) | |

Điểm hay bị dự đoán sai:
- (2) `memory` viết thường vẫn bind vào enum `MEMORY` — Boot chuyển đổi enum không phân biệt hoa thường. Nhưng `--lab.audit.sink=kafka` làm app **không khởi động**: `Failed to bind properties under 'lab.audit.sink' … No enum constant …Sink.kafka`. Enum cho bạn kiểm tra cấu hình lúc khởi động miễn phí.
- (3) và (5) cho cùng kết quả nhưng khác cơ chế: (3) là điều kiện `@ConditionalOnProperty` của chính auto-config (có trong report dạng Negative match), (5) là auto-config bị loại trước khi đánh giá (report phần **Exclusions**).
- Trong (1), `password=***` vì `application.properties` của lab đặt `lab.audit.mask-fields=password,cardNumber`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/.../OverrideSolutionTest.java`](./lab/solutions/lab/architecture/autoconfig/solutions/OverrideSolutionTest.java) — 3 test xanh.

```java
// (2) bean riêng, tái dùng DataSourceProperties (đã bind spring.datasource.*)
@Bean
@ConfigurationProperties("app.datasource.hikari")          // bind thêm các thuộc tính Hikari
HikariDataSource dataSource(DataSourceProperties props) {
    HikariDataSource ds = props.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    ds.setPoolName("orders-pool");
    return ds;
}
```

Chọn cho production: **(1) property** — `spring.datasource.hikari.maximum-pool-size=5` và `spring.datasource.hikari.pool-name=orders-pool` đều là property có sẵn, không cần code. (2) chỉ khi cần thứ property không làm được (nhiều DataSource, routing, wrapper đo đạc).

Vì sao `spring.autoconfigure.exclude` không có tác dụng với `AutoConfigurations.of(...)`: property này được đọc trong `AutoConfigurationImportSelector` — thành phần mà `@EnableAutoConfiguration` import. `ApplicationContextRunner.withConfiguration(AutoConfigurations.of(X))` đăng ký X **trực tiếp** (vẫn có sắp xếp thứ tự), không đi qua selector → không có bước exclude. Lời giải dùng một `@Configuration @EnableAutoConfiguration` thật để chứng minh exclude.
</details>

### E7
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/.../FileSinkSolutionTest.java`](./lab/solutions/lab/architecture/autoconfig/solutions/FileSinkSolutionTest.java) — 3 test xanh.

Thiết kế:
- Một auto-config riêng `FileAuditSinkAutoConfiguration` với `@AutoConfiguration(before = AuditAutoConfiguration.class)` và `@ConditionalOnProperty(sink=file)`. Nó phải chạy **trước** vì `LoggingAuditSink` có `@ConditionalOnMissingBean(AuditSink.class)` — bean file phải được đăng ký trước để logging lùi lại.
- Bean `FileAuditSink` có `@ConditionalOnMissingBean(AuditSink.class)` → bean của người dùng vẫn thắng (test `userSinkStillWins`).
- Thiếu `lab.audit.file` → ném `IllegalStateException("lab.audit.file là bắt buộc khi lab.audit.sink=file")` khi tạo bean → context không khởi động, thông báo chỉ đúng property (test `missingFileFailsFastWithAClearMessage`). Cách "chuẩn" hơn: đưa `file` vào `AuditProperties` và dùng `@Validated` + Bean Validation, hoặc viết một `FailureAnalyzer` để có khối Description/Action đẹp.

Cạm bẫy người soạn gặp khi làm bài này: `AuditProperties.Sink` là enum chỉ có `LOG, MEMORY` → `sink=file` làm **binding thất bại** trước cả khi điều kiện được xét. Phải thêm `FILE` vào enum — nghĩa là mở rộng starter bằng một module bên ngoài cũng cần starter "biết" giá trị mới. Đây là trade-off của enum: chặt chẽ nhưng khó mở rộng; dùng `String` thì mở rộng dễ nhưng mất kiểm tra lúc khởi động.
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**1. Chuỗi nhân quả:**
1. `acme-reporting-client` khai báo `spring-boot-starter-data-redis` ở scope `compile` → jar Spring Data Redis + Lettuce lên classpath của app (dependency bắc cầu).
2. `RedisAutoConfiguration` có `@ConditionalOnClass(RedisOperations.class)` → **khớp** → tạo `LettuceConnectionFactory` với mặc định `localhost:6379`, `RedisTemplate`.
3. Actuator có `RedisHealthContributorAutoConfiguration` (`@ConditionalOnBean(RedisConnectionFactory)`) → thêm `redis` health indicator.
4. `/actuator/health` tổng hợp mọi indicator → `redis: DOWN` (không kết nối được) → tổng `DOWN`, HTTP 503.
5. Liveness probe gọi `/actuator/health` → thất bại liên tục → kubelet **restart** container → vòng lặp restart.

**2. Sửa ngắn hạn (từ đúng nhất):**
1. Loại dependency bắc cầu: `<exclusion>` `spring-boot-starter-data-redis` khỏi `acme-reporting-client` (nếu client không thật sự cần Redis).
2. `spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration` (và repository auto-config nếu có).
3. `management.health.redis.enabled=false` — chỉ che triệu chứng; Redis bean vẫn tồn tại.

**3. Sửa gốc:**
- Thư viện client: Redis là chi tiết nội bộ — khai báo `optional` hoặc không kéo starter (chỉ kéo thư viện cần thiết); nếu thư viện có auto-config dùng Redis, đặt sau `@ConditionalOnProperty(..., matchIfMissing = false)`.
- Probe: **liveness không được phụ thuộc dependency bên ngoài**. Dùng `/actuator/health/liveness` (chỉ trạng thái nội bộ app) cho liveness và `/actuator/health/readiness` cho readiness (`management.endpoint.health.probes.enabled=true`, mặc định bật khi chạy trên K8s). Dependency DOWN nên làm pod hết *ready* (ngừng nhận traffic), không bị *giết*.

**4. Kiểm tra trong CI:**
- Một test khởi động context (`@SpringBootTest` hoặc `ApplicationContextRunner` + `@EnableAutoConfiguration`) lấy `ConditionEvaluationReport`, lọc auto-config **Positive**, so với danh sách "được phép" lưu trong repo (snapshot) → auto-config mới xuất hiện → test đỏ, buộc review.
- Hoặc rẻ hơn: `mvn dependency:tree` diff trong PR, cảnh báo khi xuất hiện `spring-boot-starter-*` mới.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Từ `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` trong mọi jar (qua `ImportCandidates`). Starter chỉ khai báo trong `spring.factories` (khóa `EnableAutoConfiguration`) bị bỏ qua hoàn toàn trên Boot 3 — không lỗi, không log.
2. `AutoConfigurationImportSelector` là `DeferredImportSelector`: Spring xử lý nó sau khi mọi `@Configuration` của ứng dụng đã được parse và bean definition đã đăng ký → điều kiện thấy bean của bạn. Trong cấu hình ứng dụng, thứ tự giữa các `@Configuration` phụ thuộc component scan nên `@ConditionalOnBean` có thể thấy hoặc không thấy bean tùy thứ tự → kết quả không ổn định.
3. (a) Hikari + URL tự sinh `jdbc:h2:mem:<uuid>`; (b) Hikari cho URL PostgreSQL, cấu hình `spring.datasource.hikari.*`; (c) khởi động thất bại "Failed to determine a suitable driver class" (FailureAnalyzer: `'url' attribute is not specified…`); (d) auto-config lùi lại, dùng bean của bạn.
4. Property: `spring.datasource.hikari.maximum-pool-size=30`, `spring.datasource.hikari.pool-name=...` — cả hai đều là property có sẵn → chọn cách này. Nếu cần nhiều hơn: bean tái dùng `DataSourceProperties.initializeDataSourceBuilder()`; bean từ đầu hoặc exclude là lựa chọn cuối.
5. `EmbeddedDatabaseConfiguration` (DataSource nhúng **không pool**) không áp dụng vì `EmbeddedDatabaseCondition` thấy đã có pool được hỗ trợ (Hikari) trên classpath → Boot sẽ dùng nhánh `PooledDataSourceConfiguration` (Hikari bọc H2 nhúng) thay vì nhánh không pool.
</details>
