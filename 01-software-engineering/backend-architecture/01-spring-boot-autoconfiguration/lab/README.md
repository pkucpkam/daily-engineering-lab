# ARCH-01 · Lab — Tự viết một starter và đọc quyết định của auto-configuration

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* (1) một starter được nạp **không nhờ component scan** mà nhờ file `AutoConfiguration.imports`; (2) mỗi `@Conditional*` bật/tắt bean thế nào, đọc được lý do trong condition report; (3) bốn nhánh quyết định tạo `DataSource`, mỗi nhánh một test; (4) ba cách override và vì sao `exclude` không chạy với `AutoConfigurations.of`.
> **Thời lượng:** ~60 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |

> Không cần Docker hay DB ngoài — dùng H2 in-memory. Lần build đầu tải Spring Boot 3.5.4 từ Maven Central (~40MB). Trên Windows nếu tiếng Việt thành `?`, chạy `chcp 65001`.

## 1. Cấu trúc

```text
lab/
├── README.md
├── pom.xml                                         # parent spring-boot-starter-parent 3.5.4; starter, jdbc, h2, test
├── src/main/java/lab/architecture/autoconfig/
│   ├── audit/                                      # ← "starter" (package nằm NGOÀI package của app)
│   │   ├── AuditAutoConfiguration.java             # @AutoConfiguration + @ConditionalOnClass/OnProperty/OnMissingBean
│   │   ├── AuditProperties.java                    # @ConfigurationProperties("lab.audit") — record
│   │   ├── AuditService.java, AuditSink.java
│   │   └── LoggingAuditSink.java, InMemoryAuditSink.java
│   └── app/DemoApplication.java                    # @SpringBootApplication; in bean + trích condition report
├── src/main/resources/
│   ├── META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
│   └── application.properties
├── src/test/java/lab/architecture/autoconfig/
│   ├── AuditAutoConfigurationTest.java             # 6 test: mặc định, tắt, chọn sink, back-off, thiếu class, report
│   └── DataSourceDecisionTest.java                 # 4 test: 4 nhánh quyết định DataSource
└── solutions/lab/architecture/autoconfig/solutions/
    ├── OverrideSolutionTest.java                   # E6
    └── FileSinkSolutionTest.java                   # E7
```

## 2. Chạy

```bash
mvn -B verify                                                     # 16 test (~10 giây sau lần đầu)
mvn -B -q -DskipTests verify exec:java                            # demo: bean + trích condition report
mvn -B -q exec:java -Dexec.args="--debug"                         # CONDITIONS EVALUATION REPORT đầy đủ
mvn -B -q exec:java -Dexec.args="--lab.audit.enabled=false --spring.datasource.url=jdbc:h2:mem:custom"
```

PowerShell: giữ nguyên, nhưng bọc tham số `-D` trong nháy kép: `mvn -B -q exec:java "-Dexec.args=--debug"`.

## 3. Các bước thí nghiệm

### Bước 1 — Starter được nạp từ đâu?
- `DemoApplication` ở package `...autoconfig.app`; `AuditService` ở `...autoconfig.audit` — component scan không quét tới. **Dự đoán:** có bean `AuditService` không?
- Chạy demo. Sau đó **đổi tên** file `AutoConfiguration.imports` (ví dụ thêm `.bak`), `mvn -q compile exec:java` lại. Chuyện gì xảy ra? Đổi tên lại.

### Bước 2 — Điều kiện và report
- Đọc `AuditAutoConfiguration`. **Dự đoán** cho `--lab.audit.sink=memory`, `--lab.audit.enabled=false`, `--lab.audit.sink=kafka`.
- Chạy cả ba (bài E5). Với `--debug`, tìm `AuditAutoConfiguration` trong *Positive matches* / *Negative matches*.

### Bước 3 — DataSource quyết định thế nào
- Đọc `DataSourceDecisionTest` cùng sơ đồ ở README §3.4. Chạy riêng: `mvn -B test -Dtest=DataSourceDecisionTest`.
- Trong demo, tìm dòng `EmbeddedDatabaseConfiguration` và `PooledDataSourceConfiguration` của report. Giải thích từng dòng.

### Bước 4 — Override
- Làm E6 trước khi đọc `OverrideSolutionTest`. Thử thêm `spring.autoconfigure.exclude` vào một test dùng `AutoConfigurations.of(...)` và quan sát nó **không** có tác dụng.

## 4. Kết quả của bạn

| Tham số | AuditService / sink | DataSource URL |
| :--- | :--- | :--- |
| — | | |
| `--lab.audit.sink=memory` | | |
| `--lab.audit.enabled=false` | | |
| `--lab.audit.sink=kafka` | | |

> Số tham khảo của người soạn (JDK 21.0.10, Spring Boot 3.5.4, Windows 11):
>
> ```text
> mvn -B verify → Tests run: 16, Failures: 0  (AuditAutoConfigurationTest 6 · DataSourceDecisionTest 4 · OverrideSolutionTest 3 · FileSinkSolutionTest 3)
>
> == Bean do auto-configuration tạo
> AuditService   : có, sink = LoggingAuditSink
> ... AUDIT : [arch01-demo] APP_STARTED password=*** user=demo
> DataSource     : com.zaxxer.hikari.HikariDataSource → jdbc:h2:mem:1a847050-ee92-4ba9-9416-3e8ca07295eb
>
> == Trích condition report
> MATCH    lab.architecture.autoconfig.audit.AuditAutoConfiguration
>          - @ConditionalOnClass found required class 'lab.architecture.autoconfig.audit.AuditService'
>          - @ConditionalOnProperty (lab.audit.enabled=true) matched
> NO MATCH lab.architecture.autoconfig.audit.AuditAutoConfiguration#inMemoryAuditSink
>          - @ConditionalOnProperty (lab.audit.sink=memory) did not find property 'sink'
> MATCH    lab.architecture.autoconfig.audit.AuditAutoConfiguration#loggingAuditSink
>          - @ConditionalOnMissingBean (types: ...AuditSink; SearchStrategy: all) did not find any beans
> NO MATCH o.s.b.a.jdbc.DataSourceAutoConfiguration$EmbeddedDatabaseConfiguration
>          - EmbeddedDataSource found supported pooled data source
> MATCH    o.s.b.a.jdbc.DataSourceAutoConfiguration$PooledDataSourceConfiguration
> NO MATCH o.s.b.a.jdbc.JndiDataSourceAutoConfiguration
>          - @ConditionalOnProperty (spring.datasource.jndi-name) did not find property 'spring.datasource.jndi-name'
>
> --lab.audit.sink=memory     → sink = InMemoryAuditSink
> --lab.audit.enabled=false   → AuditService: KHÔNG có;  --spring.datasource.url=jdbc:h2:mem:custom → URL đúng như khai báo
> --lab.audit.sink=kafka      → APPLICATION FAILED TO START: Failed to bind properties under 'lab.audit.sink' ... No enum constant ...Sink.kafka
>
> Boot 3.5.4: 156 auto-config ứng viên trong spring-boot-autoconfigure; report của demo: ~45 mục Positive, ~170 mục Negative (tính cả class lồng và @Bean)
> ```

## 5. Giải thích kết quả

- **Bước 1:** bỏ file `.imports` → `AuditService` biến mất, không có lỗi gì. Đó chính là kiểu hỏng khi starter Boot 2 (dùng `spring.factories`) chạy trên Boot 3.
- **`#inMemoryAuditSink` NO MATCH, `#loggingAuditSink` MATCH:** điều kiện xét theo **từng `@Bean`**, theo thứ tự khai báo. Khi `sink=memory`, bean memory được đăng ký trước → bean logging thấy đã có `AuditSink` → lùi lại.
- **`password=***`:** `lab.audit.mask-fields` bind vào `List<String>` từ chuỗi phân cách dấu phẩy — relaxed binding của Boot (`mask-fields` ↔ `maskFields`).
- **`kafka` làm app chết ngay lúc khởi động:** binding enum thất bại → `FailureAnalyzer` in *Description/Reason/Action*. Hỏng sớm lúc deploy tốt hơn chạy sai lặng lẽ.
- **DataSource:** Hikari có sẵn (kéo theo bởi `starter-jdbc`) → nhánh pooled; không có URL + có H2 → URL nhúng tự sinh có UUID (mỗi lần chạy một DB mới).

## 6. Biến thể để tự khám phá

- Thêm `spring.datasource.type=org.springframework.jdbc.datasource.SimpleDriverDataSource` — report thay đổi thế nào? Pool còn không?
- Thêm một `@Bean DataSource` thứ hai trong `DemoApplication` (không `@Primary`): bean `transactionManager` còn không? Tìm lý do trong `--debug`.
- Bỏ `matchIfMissing = true` khỏi `AuditAutoConfiguration` và chạy test — test nào đỏ? Đó là test "khóa" hành vi mặc định.

## 7. Dọn dẹp

```bash
mvn -q clean
```
