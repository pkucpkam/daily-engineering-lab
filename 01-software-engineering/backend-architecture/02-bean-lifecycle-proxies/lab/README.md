# ARCH-02 · Lab — Nhìn từng bước vòng đời bean và hai loại proxy

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* (1) 13 sự kiện vòng đời của một bean theo đúng thứ tự, và proxy xuất hiện ở bước thứ 10; (2) cùng một bean thành `$Proxy38` (JDK) hoặc `LifecycleBean$$SpringCGLIB$$0` (CGLIB) chỉ bằng một cờ; (3) self-invocation: interceptor chạy **1** lần cho 2 method; (4) method `final` trên CGLIB proxy trả `"100 null"` — interceptor **0** lần; (5) proxy tự viết bằng `java.lang.reflect.Proxy`.
> **Thời lượng:** ~45 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |

> Chỉ dùng `spring-context` + `spring-aop` (qua `spring-boot-starter`), không chạy Spring Boot, không cần DB. Trên Windows nếu tiếng Việt thành `?`, chạy `chcp 65001`.

## 1. Cấu trúc

```text
lab/
├── README.md
├── pom.xml
├── src/main/java/lab/architecture/proxies/
│   ├── LifecycleBean.java              # implement mọi hook: Aware, InitializingBean, DisposableBean, @PostConstruct…
│   ├── LabConfig.java                  # @Bean(initMethod, destroyMethod) + BPP static
│   ├── TimingProxyPostProcessor.java   # BPP: before = ghi log, after = bọc proxy nếu có @Timed
│   ├── PriceService.java               # class có self-invocation và method final
│   ├── HandmadeProxy.java              # JDK dynamic proxy tự viết
│   ├── ProxyLabRunner.java             # in vòng đời + thí nghiệm CGLIB
│   └── LifecycleLog, CallCounter, ProxyKinds, Timed, Greeter, GreetingSource
├── src/test/java/lab/architecture/proxies/
│   └── LifecycleAndProxyTest.java      # 8 test
└── solutions/lab/architecture/proxies/solutions/
    ├── SelfInvocationSolutionTest.java # E6 — 3 cách sửa self-invocation
    └── SlowConnectionSolutionTest.java # E7 — BPP bọc DataSource
```

## 2. Chạy

```bash
mvn -B verify                                   # 12 test
mvn -B -q compile exec:java                     # JDK proxy
mvn -B -q exec:java -Dlab.cglib=true            # CGLIB
```

PowerShell: `mvn -B -q exec:java "-Dlab.cglib=true"`.

## 3. Các bước thí nghiệm

### Bước 1 — Vòng đời
- Đọc `LifecycleBean` và `TimingProxyPostProcessor`. **Dự đoán** thứ tự 13 dòng log (ghi vào `my-notes.md`) trước khi chạy.
- Chạy `exec:java`. Ở dòng nào bean bắt đầu là proxy? Ở `@PostConstruct`, `this` là gì?

### Bước 2 — JDK vs CGLIB
- **Dự đoán:** với `-Dlab.cglib=true`, `instanceof LifecycleBean` đổi thế nào?
- Chạy cả hai. Ghi tên class proxy.

### Bước 3 — Self-invocation và `final`
- Đọc `PriceService`. **Dự đoán** số lần interceptor chạy sau `quote`, `format`, `finalQuote`, và kết quả của `finalQuote(100)`.
- Đọc khối `== CGLIB` của output.

### Bước 4 — Cảnh báo "not eligible"
- Đọc 3 dòng `WARN … not eligible for getting processed by all BeanPostProcessors`. Bean nào? Vì sao? (bài E5)
- Thử: đổi `lifecycleLog()` và `callCounter()` trong `LabConfig` thành `static`. Cảnh báo cho `labConfig` có biến mất không?

## 4. Kết quả của bạn

| Thí nghiệm | Dự đoán | Thực tế |
| :--- | :--- | :--- |
| Dòng proxy xuất hiện | | |
| Tên class proxy (JDK / CGLIB) | | |
| interceptor sau `quote` / `format` / `finalQuote` | | |
| `finalQuote(100)` | | |

> Số tham khảo của người soạn (JDK 21.0.10, Spring Framework 6.2.x qua Boot 3.5.4, Windows 11):
>
> ```text
> mvn -B verify → Tests run: 12, Failures: 0  (LifecycleAndProxyTest 8 · SelfInvocationSolutionTest 3 · SlowConnectionSolutionTest 1)
>
> == Vòng đời của lifecycleBean (proxyTargetClass=false)
> WARN ... Bean 'labConfig' ... is not eligible for getting processed by all BeanPostProcessors ...
> WARN ... Bean 'lifecycleLog' ... (tương tự)
> WARN ... Bean 'callCounter' ... (tương tự)
> getBean trả về : JDK dynamic proxy ($Proxy38)
> instanceof LifecycleBean? false · instanceof Greeter? true
> greet → Xin chào, An
>    1. constructor (instantiate)
>    2. @Autowired setter (populate properties)
>    3. BeanNameAware.setBeanName(lifecycleBean)
>    4. BeanFactoryAware.setBeanFactory
>    5. ApplicationContextAware.setApplicationContext
>    6. BeanPostProcessor.before (bean là LifecycleBean)
>    7. @PostConstruct
>    8. InitializingBean.afterPropertiesSet
>    9. @Bean(initMethod)
>    10. BeanPostProcessor.after → trả về PROXY JDK dynamic proxy ($Proxy38)
>    D1. @PreDestroy
>    D2. DisposableBean.destroy
>    D3. @Bean(destroyMethod)
>
> == CGLIB: self-invocation và method final
> proxy.quote(100)      = 100 VND   interceptor chạy: 1 lần (quote gọi format nội bộ — format KHÔNG bị chặn)
> proxy.format(100)     = 100 VND   interceptor chạy: 2
> proxy.finalQuote(100) = 100 null   interceptor chạy: 2 (final: không chặn, field null)
>
> -Dlab.cglib=true → getBean trả về : CGLIB subclass (LifecycleBean$$SpringCGLIB$$0) · instanceof LifecycleBean? true
> ```

## 5. Giải thích kết quả

- **Proxy chỉ xuất hiện ở bước 10.** Mọi hook trước đó (kể cả `@PostConstruct`) chạy trên object thật. Container lưu thứ BPP trả về → `getBean` nhận proxy.
- **`ApplicationContextAware` và `@PostConstruct` nằm trong vùng "BPP before"** — chúng do các BPP nội bộ gọi, không phải bước riêng của container.
- **JDK proxy không `instanceof LifecycleBean`** — nó là class `$Proxy38` chỉ implement `Greeter`. Inject theo `LifecycleBean` sẽ lỗi.
- **`quote` → `format` nội bộ:** `this` trong `quote` là target, nên `format` không đi qua interceptor (README §3.5).
- **`finalQuote` trả `"100 null"`:** CGLIB không override method final → code gốc chạy trên object proxy; object proxy được Objenesis tạo không qua constructor → `currency` = `null` (README §3.4).
- **Cảnh báo "not eligible":** BPP phụ thuộc `LifecycleLog`/`CallCounter` (là `@Bean` instance của `LabConfig`) → ba bean bị tạo sớm. Nếu một trong số đó có `@Transactional`, nó sẽ mất transaction (bài E8).

## 6. Biến thể để tự khám phá

- Thêm `@Scope("prototype")` cho `lifecycleBean` và gọi `getBean` hai lần rồi đóng context: dòng `D1..D3` còn không? Vì sao?
- Đánh dấu `LifecycleBean` là `final` và chạy với `-Dlab.cglib=true`: lỗi gì? Không có cờ thì sao (JDK proxy)?
- Trong `HandmadeProxy`, bỏ đoạn `catch (InvocationTargetException e)` và cho target ném `IllegalArgumentException`: caller nhận exception gì? (gợi ý: `UndeclaredThrowableException`).

## 7. Dọn dẹp

```bash
mvn -q clean
```
