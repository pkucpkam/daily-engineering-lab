---
id: ARCH-01
title: "Spring Boot auto-configuration"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: []
related_lessons: [ARCH-02, ARCH-03, DB-14, CQ-08]
related_existing: []
last_updated: 2026-12-13
---

# ARCH-01 · Spring Boot auto-configuration

> **TL;DR** — Auto-configuration là những class `@Configuration` bình thường mà Spring Boot nạp **sau** cấu hình của bạn, mỗi bean được bọc trong các **điều kiện** (`@ConditionalOnClass`, `@ConditionalOnMissingBean`, `@ConditionalOnProperty`…). Danh sách ứng viên nằm trong file `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` của mỗi jar (Boot 3 **không** còn đọc `spring.factories` cho auto-config). Boot 3.5.4 có **156** ứng viên; app demo trong lab chỉ dùng một phần nhỏ, report liệt kê ~45 mục khớp và ~170 mục không khớp. Quy tắc vàng: **bean của bạn thắng** — auto-config dùng `@ConditionalOnMissingBean` để lùi lại. Override theo thứ tự ưu tiên: **property → customizer → bean của mình (tái dùng `*Properties` của Boot) → exclude**. Muốn biết vì sao một bean có/không có: chạy với `--debug` để xem **CONDITIONS EVALUATION REPORT**. Lab tự viết một starter audit, có 16 test `ApplicationContextRunner` (10 test của lab, 6 test lời giải), mỗi context dựng trong vài chục ms, và tái hiện từng nhánh quyết định tạo `DataSource`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |

**Phạm vi bắt buộc**
- @Conditional*
- spring.factories / AutoConfiguration.imports
- starter
- debug=true condition report
- tự viết starter

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Spring Boot quyết định tạo DataSource như thế nào? → §3.4, lab bước 3
- Override 1 bean auto-config đúng cách? → §3.5, bài E6

**Ý tưởng lab / demo**
- Tự viết 1 starter nhỏ có @ConditionalOnProperty

**Tài liệu gốc gợi ý**
- Spring Framework Reference
- Release It!
- Microsoft REST API Guidelines
- Resilience4j docs

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề: tại sao phải biết cái này?

Ba tình huống có thật trong các team dùng Spring Boot:

1. **"Tôi chỉ thêm một dependency mà app không khởi động được."** Thêm `spring-boot-starter-data-jpa` để thử, app chết với `Failed to configure a DataSource: 'url' attribute is not specified and no embedded datasource could be configured`. Không ai viết dòng code nào tạo DataSource — vậy ai đòi nó?
2. **"Tôi tự tạo `ObjectMapper` để bật một option, và toàn bộ API đổi định dạng ngày."** Bean tự định nghĩa đã thay **toàn bộ** `ObjectMapper` của Boot, mất luôn các module (`JavaTimeModule`) và property `spring.jackson.*` mà Boot vẫn áp dụng.
3. **"Nâng Spring Boot 2.7 → 3.x, thư viện nội bộ ngừng hoạt động, không có lỗi gì."** Starter nội bộ đăng ký auto-config qua `spring.factories` — Boot 3 không còn đọc khóa đó, starter bị bỏ qua **im lặng**.

Cả ba đều xuất phát từ việc coi auto-configuration là "phép màu". Thực tế nó là một cơ chế có quy tắc rõ ràng và **có report giải thích từng quyết định**. Biết đọc report và biết các quy tắc, bạn sửa mỗi tình huống trên trong 5 phút.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: một khách sạn có phòng "trang bị sẵn".** Khi bạn nhận phòng (khởi động app), lễ tân (Boot) đi qua một danh sách 156 món đồ có thể trang bị. Với mỗi món, lễ tân kiểm tra điều kiện: *"khách có mang theo máy pha cà phê không?"* (bean của bạn — nếu có thì không đặt thêm), *"phòng có ổ cắm loại này không?"* (class trên classpath), *"khách có ghi trong phiếu đặt phòng là không muốn không?"* (property). Lễ tân **chờ bạn dỡ hết hành lý xong** rồi mới trang bị (auto-config chạy **sau** cấu hình của bạn), và ghi lại sổ: món nào đặt, món nào không, vì sao (condition report).

```mermaid
flowchart TD
    A["@SpringBootApplication<br/>= @SpringBootConfiguration + @ComponentScan + @EnableAutoConfiguration"] --> B["1. Xử lý cấu hình CỦA BẠN<br/>(component scan, @Configuration, @Bean)"]
    A --> C["2. AutoConfigurationImportSelector<br/>(DeferredImportSelector — chạy SAU bước 1)"]
    C --> D["Đọc ứng viên từ mọi jar:<br/>META-INF/spring/...AutoConfiguration.imports<br/>(Boot 3.5.4: 156 class)"]
    D --> E["Lọc nhanh bằng metadata<br/>(OnClass / OnBean / OnWebApplication)<br/>không cần nạp class"]
    E --> F["Bỏ exclude<br/>(spring.autoconfigure.exclude, @SpringBootApplication(exclude=...))"]
    F --> G["Sắp thứ tự<br/>@AutoConfiguration(before/after), @AutoConfigureOrder"]
    G --> H["Đánh giá đầy đủ @Conditional*<br/>trên class và từng @Bean"]
    B --> H
    H --> I["Bean được tạo + ConditionEvaluationReport<br/>(--debug / actuator /conditions)"]
```

**Chỗ ẩn dụ không còn đúng:** lễ tân khách sạn có thể quay lại hỏi bạn. Auto-config thì không — nó quyết định một lần lúc khởi động dựa trên trạng thái **bean definition** (chưa phải bean đã tạo). Một bean bạn đăng ký *sau* đó (ví dụ trong `ApplicationRunner`) không làm auto-config lùi lại.

---

## 3. Cơ chế bên trong

### 3.1 `@Conditional` — nền móng từ Spring Framework

`@Conditional(SomeCondition.class)` (Spring 4.0) gắn vào `@Configuration` hoặc `@Bean`: Spring gọi `Condition.matches(context, metadata)`; `false` → class/bean bị bỏ qua. Spring Boot xây trên đó một bộ condition dùng sẵn:

| Annotation | Khớp khi | Dùng cho |
| :--- | :--- | :--- |
| `@ConditionalOnClass` / `OnMissingClass` | class có/không có trên classpath | "chỉ cấu hình Hikari nếu jar Hikari có mặt" |
| `@ConditionalOnBean` / `OnMissingBean` | đã có/chưa có bean definition kiểu/tên đó | **back-off**: bean của người dùng thắng |
| `@ConditionalOnSingleCandidate` | đúng 1 bean (hoặc 1 `@Primary`) | `JdbcTemplate` cần *một* DataSource |
| `@ConditionalOnProperty` | property có (và bằng `havingValue`) | bật/tắt, chọn cài đặt |
| `@ConditionalOnResource` | file tồn tại | `logback.xml`… |
| `@ConditionalOnWebApplication` / `OnNotWebApplication` | loại ứng dụng (servlet/reactive) | MVC vs WebFlux |
| `@ConditionalOnExpression` | SpEL đúng | hiếm khi nên dùng |
| `@ConditionalOnJava`, `OnCloudPlatform`, `OnThreading` | phiên bản Java, nền tảng (K8s…), virtual threads (3.2+) | |

`@ConditionalOnProperty(prefix="lab.audit", name="enabled", havingValue="true", matchIfMissing=true)` đọc là: "bật nếu `lab.audit.enabled=true` **hoặc không khai báo**". `matchIfMissing` quyết định mặc định bật hay tắt — một chi tiết dễ sai.

**Điều kiện ở mức class được đánh giá trước** — nếu class không khớp, không `@Bean` nào bên trong được xét. Vì vậy `@ConditionalOnClass` thường đặt ở class, `@ConditionalOnMissingBean` đặt ở từng `@Bean`.

### 3.2 Từ `spring.factories` tới `AutoConfiguration.imports`

| Phiên bản | Nơi đăng ký auto-config |
| :--- | :--- |
| Boot 1.x – 2.6 | `META-INF/spring.factories`, khóa `org.springframework.boot.autoconfigure.EnableAutoConfiguration=a.B,c.D` |
| Boot 2.7 | thêm `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` (mỗi dòng một class); `spring.factories` vẫn đọc nhưng deprecated |
| **Boot 3.x** | **chỉ** `AutoConfiguration.imports`. Khóa `EnableAutoConfiguration` trong `spring.factories` bị **bỏ qua** |

`spring.factories` vẫn còn trong Boot 3 cho các thứ khác (`ApplicationContextInitializer`, `EnvironmentPostProcessor`, `FailureAnalyzer`…) — chỉ có auto-config là chuyển đi. Đây là nguyên nhân của tình huống 3 ở §1.

Annotation `@AutoConfiguration` (Boot 2.7+) = `@Configuration(proxyBeanMethods = false)` + khai báo `before`/`after` để sắp thứ tự. Ví dụ `DataSourceTransactionManagerAutoConfiguration` khai báo `after = DataSourceAutoConfiguration.class` vì nó cần biết đã có DataSource chưa.

**Lọc nhanh bằng metadata:** đánh giá 156 class bằng reflection thì chậm. `spring-boot-autoconfigure-processor` sinh lúc build file `META-INF/spring-autoconfigure-metadata.properties` (Boot 3.5.4: ~900 dòng) chứa sẵn điều kiện `OnClass`, `OnBean`… dạng chuỗi. `AutoConfigurationImportFilter` loại phần lớn ứng viên **mà không cần nạp class** của chúng.

### 3.3 Vì sao `@ConditionalOnMissingBean` hoạt động — thứ tự là tất cả

`@EnableAutoConfiguration` import `AutoConfigurationImportSelector`, một **`DeferredImportSelector`**: Spring xử lý nó **sau khi** mọi `@Configuration` thông thường (của bạn, từ component scan) đã được parse và bean definition đã được đăng ký. Do đó lúc `@ConditionalOnMissingBean(DataSource.class)` được đánh giá, bean `DataSource` bạn khai báo đã nằm trong registry → auto-config lùi lại.

Hệ quả quan trọng:
- `@ConditionalOnBean`/`OnMissingBean` **chỉ đáng tin trong auto-configuration**. Dùng chúng trong `@Configuration` của ứng dụng thì kết quả phụ thuộc thứ tự component scan — tài liệu Spring Boot cảnh báo rõ điều này.
- Điều kiện xét **bean definition**, không xét bean đã khởi tạo; và xét theo thứ tự đăng ký — trong cùng một class, `@Bean` khai báo trước được đăng ký trước (lab dùng điều này để `inMemoryAuditSink` thắng `loggingAuditSink` khi `sink=memory`).
- `ApplicationContextRunner` + `AutoConfigurations.of(X.class)` nạp class X **trực tiếp**, không qua `AutoConfigurationImportSelector` → **`spring.autoconfigure.exclude` không có tác dụng** trong kiểu test này (lab phát hiện điều này khi viết lời giải E6).

### 3.4 Spring Boot quyết định tạo DataSource như thế nào?

Đây là cây quyết định của `DataSourceAutoConfiguration` (Boot 3.5), mỗi nhánh có một test trong lab (`DataSourceDecisionTest`):

```mermaid
flowchart TD
    S["DataSourceAutoConfiguration<br/>@ConditionalOnClass(DataSource, EmbeddedDatabaseType)<br/>@ConditionalOnMissingBean(type = r2dbc ConnectionFactory)"] --> U{"Bạn đã khai báo<br/>bean DataSource?"}
    U -->|có| B1["Lùi lại — dùng bean của bạn<br/>(test userDataSourceBean_…)"]
    U -->|không| P{"PooledDataSourceCondition:<br/>có spring.datasource.type<br/>HOẶC có pool trên classpath<br/>(Hikari, Tomcat, DBCP2, Oracle UCP)?"}
    P -->|có| H["PooledDataSourceConfiguration<br/>→ thử lần lượt Hikari → Tomcat → DBCP2 → OracleUcp → Generic<br/>(Hikari có sẵn trong starter-jdbc → thắng)"]
    P -->|không| E["EmbeddedDatabaseConfiguration<br/>(DB nhúng không pool)"]
    H --> URL{"spring.datasource.url<br/>(hoặc JdbcConnectionDetails)?"}
    URL -->|có| OK["HikariDataSource cho URL đó<br/>+ spring.datasource.hikari.*"]
    URL -->|không| EMB{"Có DB nhúng<br/>(H2/HSQL/Derby) trên classpath?"}
    EMB -->|có| MEM["URL tự sinh jdbc:h2:mem:&lt;uuid&gt;"]
    EMB -->|không| FAIL["Lỗi: Failed to determine a suitable driver class<br/>(FailureAnalyzer in: 'url' attribute is not specified…)"]
```

Chi tiết đáng nhớ:
- `Hikari` (sizing: [DB-14](../../database/14-connection-pool-sizing/README.md)) được chọn mặc định vì `spring-boot-starter-jdbc` (và `data-jpa`) kéo nó vào; đổi pool bằng `spring.datasource.type` hoặc loại Hikari khỏi dependency.
- Từ Boot 3.1, thông tin kết nối đi qua **`JdbcConnectionDetails`** — Testcontainers ([CQ-08](../../code-quality/08-testcontainers/README.md)) (`@ServiceConnection`) hoặc Docker Compose support cung cấp bean này, nên test không cần `spring.datasource.url`.
- `JndiDataSourceAutoConfiguration` khớp khi có `spring.datasource.jndi-name` — dùng khi deploy WAR vào app server (JBoss) có DataSource do server quản lý.
- `DataSourceTransactionManagerAutoConfiguration` dùng `@ConditionalOnSingleCandidate(DataSource.class)`: khai báo **hai** DataSource mà không đánh dấu `@Primary` → không có `TransactionManager`/`JdbcTemplate` tự động.

### 3.5 Override một bean auto-config đúng cách

Theo thứ tự ưu tiên (từ nhẹ nhất):

| # | Cách | Ví dụ | Giữ được gì của Boot |
| :--- | :--- | :--- | :--- |
| 1 | **Property** | `spring.datasource.hikari.maximum-pool-size=20`, `spring.jackson.serialization.write-dates-as-timestamps=false` | mọi thứ |
| 2 | **Customizer** (hook Boot cung cấp) | `Jackson2ObjectMapperBuilderCustomizer`, `WebServerFactoryCustomizer`, `RestClientCustomizer`, `HibernatePropertiesCustomizer` | mọi thứ, chỉ thêm phần của bạn |
| 3 | **Bean của mình**, tái dùng `*Properties`/builder của Boot | `DataSourceProperties.initializeDataSourceBuilder()`, `Jackson2ObjectMapperBuilder.build()` | binding property, module mặc định |
| 4 | **Bean của mình từ đầu** | `new ObjectMapper()` | không gì cả — tình huống 2 ở §1 |
| 5 | **Exclude** | `spring.autoconfigure.exclude=...`, `@SpringBootApplication(exclude = …)` | không gì cả, tắt toàn bộ auto-config đó |

Nguyên tắc: **chọn cách nhỏ nhất đủ dùng**. Cách 4 và 5 hợp lệ nhưng bạn nhận trách nhiệm cho mọi thứ Boot từng làm.

### 3.6 Viết một starter

Quy ước của Spring Boot cho thư viện của bên thứ ba:

- **Hai module:** `acme-spring-boot-autoconfigure` (code + `AutoConfiguration.imports`) và `acme-spring-boot-starter` (pom rỗng, chỉ khai báo dependency vào autoconfigure + thư viện). Thư viện nhỏ có thể gộp làm một (như lab).
- **Tên:** `spring-boot-starter-*` dành cho Spring; của bạn đặt `acme-spring-boot-starter`.
- **Không dựa vào component scan:** package của starter không được nằm dưới package của ứng dụng; đăng ký qua `AutoConfiguration.imports`.
- **Mọi `@Bean` có `@ConditionalOnMissingBean`**; class có `@ConditionalOnClass` cho thư viện liên quan; công tắc tắt bằng `@ConditionalOnProperty`.
- **Cấu hình bằng `@ConfigurationProperties`** với tiền tố riêng (`acme.audit.*`); thêm `spring-boot-configuration-processor` để IDE có gợi ý/autocomplete.
- **Test bằng `ApplicationContextRunner`**: mỗi kịch bản (property, bean người dùng, thiếu class với `FilteredClassLoader`) là một context nhỏ dựng trong vài chục ms.

### 3.7 Condition report

```bash
java -jar app.jar --debug                 # hoặc debug=true trong application.properties
```

In `CONDITIONS EVALUATION REPORT` gồm 4 phần:
- **Positive matches** — auto-config/bean được áp dụng, kèm điều kiện đã khớp.
- **Negative matches** — không áp dụng, kèm **lý do** (`did not find required class`, `found beans of type`, `did not find property`).
- **Exclusions** — bị exclude tường minh.
- **Unconditional classes** — auto-config không có điều kiện ở mức class.

`--debug` chỉ bật debug cho một số logger lõi (không phải toàn bộ app). Khi có Actuator: `GET /actuator/conditions` trả cùng nội dung dạng JSON. Khi app **không khởi động được**, `FailureAnalyzer` in khối `APPLICATION FAILED TO START` với *Description* và *Action* — đọc phần đó trước khi đọc stack trace.

---

## 4. Code minh họa

### 4.1 Sai: auto-config không biết lùi

```java
// ❌ Không có điều kiện nào: luôn tạo bean, người dùng không thay được (hai bean cùng kiểu → lỗi khi inject)
@Configuration
public class AuditConfig {
    @Bean AuditSink auditSink() { return new LoggingAuditSink(); }
}
// ❌ ...và được nạp nhờ component scan "tình cờ" vì cùng package gốc với app
```

### 4.2 Đúng: auto-config có điều kiện (rút gọn từ lab)

```java
@AutoConfiguration
@ConditionalOnClass(AuditService.class)
@ConditionalOnProperty(prefix = "lab.audit", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(AuditProperties.class)
public class AuditAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(AuditSink.class)
    @ConditionalOnProperty(prefix = "lab.audit", name = "sink", havingValue = "memory")
    public InMemoryAuditSink inMemoryAuditSink() { return new InMemoryAuditSink(); }

    @Bean
    @ConditionalOnMissingBean(AuditSink.class)
    public LoggingAuditSink loggingAuditSink() { return new LoggingAuditSink(); }

    @Bean
    @ConditionalOnMissingBean
    public AuditService auditService(AuditSink sink, AuditProperties props) { return new AuditService(sink, props); }
}
```

```text
# src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
lab.architecture.autoconfig.audit.AuditAutoConfiguration
```

### 4.3 Test auto-config

```java
new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(AuditAutoConfiguration.class))
    .withUserConfiguration(UserSinkConfig.class)            // người dùng tự khai báo AuditSink
    .run(ctx -> assertThat(ctx).hasBean("mySink").doesNotHaveBean(LoggingAuditSink.class));
```

### 4.4 Legacy corner (Java 7 / JBoss)

- **Spring Boot 1.5** là bản cuối chạy được trên **Java 7** (Boot 2.0 yêu cầu Java 8). Cơ chế giống hệt, nhưng auto-config đăng ký trong `spring.factories` và không có `@AutoConfiguration` (dùng `@Configuration` + `@AutoConfigureAfter`).
- Nhiều app JBoss là **Spring 3/4 không có Boot**: không có auto-configuration — mọi bean khai báo tường minh trong XML (`applicationContext.xml`) hoặc `@Configuration`. "Override" ở đó = sửa XML. Khi đọc code legacy, tìm `<context:component-scan>`, `<bean id="dataSource" …>`, `<jee:jndi-lookup>`.
- **DataSource trên JBoss** thường do server quản lý (`standalone.xml`, JNDI `java:jboss/datasources/AppDS`). Nếu migrate sang Boot WAR trên JBoss: `spring.datasource.jndi-name=java:jboss/datasources/AppDS` → `JndiDataSourceAutoConfiguration` khớp và pool vẫn do JBoss quản lý (cấu hình pool ở `standalone.xml`, không phải `spring.datasource.hikari.*`).
- Spring 4.0 đã có `@Conditional` + `@Profile` — có thể viết "auto-config thủ công" cho app Spring 4 thuần.

---

## 5. Quan sát & đo đạc

Output lab (chi tiết [lab/README.md](./lab/README.md)):

```text
== Bean do auto-configuration tạo
AuditService   : có, sink = LoggingAuditSink
... AUDIT : [arch01-demo] APP_STARTED password=*** user=demo
DataSource     : com.zaxxer.hikari.HikariDataSource → jdbc:h2:mem:1a847050-ee92-4ba9-9416-3e8ca07295eb

== Trích condition report
MATCH    lab.architecture.autoconfig.audit.AuditAutoConfiguration
         - @ConditionalOnClass found required class 'lab.architecture.autoconfig.audit.AuditService'
         - @ConditionalOnProperty (lab.audit.enabled=true) matched
NO MATCH lab.architecture.autoconfig.audit.AuditAutoConfiguration#inMemoryAuditSink
         - @ConditionalOnProperty (lab.audit.sink=memory) did not find property 'sink'
NO MATCH o.s.b.a.jdbc.DataSourceAutoConfiguration$EmbeddedDatabaseConfiguration
         - EmbeddedDataSource found supported pooled data source
MATCH    o.s.b.a.jdbc.DataSourceAutoConfiguration$PooledDataSourceConfiguration
         - ... PooledDataSource found supported DataSource ...
NO MATCH o.s.b.a.jdbc.JndiDataSourceAutoConfiguration
         - @ConditionalOnProperty (spring.datasource.jndi-name) did not find property 'spring.datasource.jndi-name'
```

| Câu hỏi | Cách xem |
| :--- | :--- |
| Vì sao bean X có/không có? | `--debug` → tìm tên auto-config trong Positive/Negative matches |
| Auto-config nào có trên classpath? | `unzip -p <jar> META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` |
| Bean nào đang tồn tại, từ đâu ra? | Actuator `/actuator/beans` (kèm `resource`), `/actuator/conditions` |
| Property nào đang có hiệu lực, từ nguồn nào? | Actuator `/actuator/env`, `/actuator/configprops` |
| App không khởi động | khối `APPLICATION FAILED TO START` (FailureAnalyzer) |
| Khởi động chậm do auto-config? | `spring.main.lazy-initialization` (đo thử), `ApplicationStartup` (`BufferingApplicationStartup` + `/actuator/startup`) |

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Dựa vào auto-config + property | ít code, theo chuẩn cộng đồng, nâng cấp dễ | "phép màu" với người không biết đọc report | mặc định |
| Customizer | giữ mặc định của Boot | phải biết customizer nào tồn tại | chỉnh một phần |
| Bean tự viết | kiểm soát hoàn toàn | mất property binding/mặc định; tự lo khi nâng cấp | cấu hình Boot không hỗ trợ (2 DataSource, routing) |
| Exclude | tắt hẳn hành vi không muốn | phải tự cấu hình lại nếu cần | auto-config gây xung đột |
| Viết starter nội bộ | chuẩn hóa cấu hình chung (logging, audit, security) cho nhiều service | chi phí bảo trì, phiên bản tương thích Boot | ≥ 3 service lặp lại cùng cấu hình |

**Không nên viết starter** cho cấu hình chỉ một service dùng — một `@Configuration` bình thường là đủ. Và không nên biến starter thành "framework nội bộ" ẩn quá nhiều hành vi: người dùng phải tắt được từng phần bằng property.

---

## 7. Cạm bẫy production

1. **Bean tự định nghĩa thay hết mặc định** — `@Bean ObjectMapper` mới → mất `JavaTimeModule`, `spring.jackson.*`; ngày thành mảng số → dùng `Jackson2ObjectMapperBuilderCustomizer` hoặc build từ `Jackson2ObjectMapperBuilder`.
2. **Starter dùng `spring.factories` sau khi lên Boot 3** — auto-config không nạp, không lỗi → chuyển sang `AutoConfiguration.imports`; thêm test `ApplicationContextRunner` với `@EnableAutoConfiguration` để phát hiện.
3. **Hai DataSource không có `@Primary`** — `@ConditionalOnSingleCandidate` thất bại → không có `TransactionManager`, `@Transactional` báo lỗi "No qualifying bean of type TransactionManager" → đánh dấu `@Primary` hoặc khai báo transaction manager tường minh.
4. **`@ConditionalOnBean` trong cấu hình ứng dụng** — kết quả đổi theo thứ tự scan, chạy đúng trên máy dev, sai trên server → chỉ dùng trong auto-config, hoặc dùng `ObjectProvider<T>.getIfAvailable()`.
5. **Dependency kéo theo auto-config ngoài ý muốn** — thêm thư viện có `spring-boot-starter-data-redis` bắc cầu → app cố kết nối Redis `localhost:6379` lúc health check → `/actuator/health` DOWN → K8s restart pod → kiểm tra `mvn dependency:tree` và condition report; exclude hoặc tắt health indicator.
6. **`matchIfMissing` sai** — tính năng tốn kém (ví dụ gửi audit sang hệ thống ngoài) bật mặc định ở mọi service chỉ vì thêm starter → tính năng có chi phí/side effect nên `matchIfMissing = false` (opt-in).

---

## 8. Liên hệ thực tế công việc

- Chạy service của bạn với `--debug` một lần, lưu report. Đếm số auto-config Positive. Có cái nào bạn không ngờ tới (Redis, Mail, Kafka…)? Vì dependency nào?
- Tìm trong codebase các `@Bean ObjectMapper`, `@Bean RestTemplate`, `@Bean DataSource` — mỗi cái có thật sự cần thay toàn bộ, hay một customizer/property là đủ?
- Nếu nhiều service lặp lại cùng đoạn cấu hình (correlation id filter, audit, client HTTP nội bộ), đó là ứng viên cho một starter nội bộ — với `ApplicationContextRunner` test cho từng điều kiện.
- Với hệ thống JBoss: ghi lại DataSource JNDI nào app đang dùng và pool được cấu hình ở đâu — thông tin cần thiết nếu sau này migrate.

---

## 9. Self-check — Explain-back

1. `@EnableAutoConfiguration` nạp danh sách auto-config từ đâu (Boot 3)? Điều gì xảy ra với một starter chỉ khai báo trong `spring.factories`?
2. Vì sao `@ConditionalOnMissingBean` trong auto-config nhìn thấy bean bạn khai báo, dù bạn không quy định thứ tự? Vì sao không nên dùng nó trong `@Configuration` của ứng dụng?
3. Mô tả cây quyết định tạo `DataSource` khi: (a) có H2, không URL; (b) có URL PostgreSQL; (c) không có DB nhúng, không URL; (d) bạn tự khai báo bean.
4. Bạn cần pool size 30 và một `poolName` riêng. Liệt kê các cách override theo thứ tự ưu tiên và chọn cách phù hợp.
5. Đọc dòng report: `NO MATCH …EmbeddedDatabaseConfiguration — EmbeddedDataSource found supported pooled data source`. Nghĩa là gì?

---

## 10. Cheatsheet 1 trang

- `@SpringBootApplication` = `@SpringBootConfiguration` + `@ComponentScan` + `@EnableAutoConfiguration`.
- Ứng viên: `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` (Boot 3). `spring.factories` → **bị bỏ qua** cho auto-config.
- `AutoConfigurationImportSelector` là `DeferredImportSelector` → chạy **sau** cấu hình của bạn → `@ConditionalOnMissingBean` = bean của bạn thắng.
- Điều kiện hay dùng: `OnClass` (class), `OnMissingBean` (từng bean), `OnProperty(..., matchIfMissing)`, `OnSingleCandidate`, `OnWebApplication`.
- Override: property → customizer → bean riêng tái dùng `*Properties`/builder → bean từ đầu → exclude.
- DataSource: bean của bạn? → pool trên classpath? (Hikari) → URL/`JdbcConnectionDetails`? → DB nhúng? → lỗi "Failed to determine a suitable driver class".
- Debug: `--debug` (CONDITIONS EVALUATION REPORT), `/actuator/conditions`, `/actuator/beans`, `/actuator/configprops`, khối `APPLICATION FAILED TO START`.
- Starter: `xxx-spring-boot-starter` + `xxx-spring-boot-autoconfigure`, `@AutoConfiguration`, `@ConfigurationProperties` + configuration-processor, test bằng `ApplicationContextRunner` + `FilteredClassLoader`.

---

## 11. Tài liệu tham khảo

- [Spring Boot Reference — Auto-configuration](https://docs.spring.io/spring-boot/reference/using/auto-configuration.html) — thay thế dần, disable, condition report.
- [Spring Boot Reference — Creating Your Own Auto-configuration](https://docs.spring.io/spring-boot/reference/features/developing-auto-configuration.html) — `@AutoConfiguration`, condition annotations, cảnh báo về `@ConditionalOnBean`, quy ước đặt tên starter, test bằng `ApplicationContextRunner`.
- [Spring Boot Reference — Data Access: Configure a DataSource](https://docs.spring.io/spring-boot/how-to/data-access.html) — DataSource tùy biến, nhiều DataSource.
- [Spring Boot 3.0 Migration Guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-3.0-Migration-Guide) — auto-configuration registration không còn qua `spring.factories`.
- Mã nguồn [`DataSourceAutoConfiguration`](https://github.com/spring-projects/spring-boot/blob/v3.5.4/spring-boot-project/spring-boot-autoconfigure/src/main/java/org/springframework/boot/autoconfigure/jdbc/DataSourceAutoConfiguration.java) — đọc trực tiếp cây điều kiện ở §3.4.
- Spring Framework Reference — [`@Conditional`](https://docs.spring.io/spring-framework/reference/core/beans/java/composing-configuration-classes.html#beans-java-conditional) và `DeferredImportSelector`.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
