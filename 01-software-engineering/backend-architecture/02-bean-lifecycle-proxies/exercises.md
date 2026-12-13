# ARCH-02 · Bài tập — Bean lifecycle & proxies (JDK vs CGLIB)

> Làm theo thứ tự. **Đừng mở [`solutions.md`](./solutions.md) trước khi tự làm xong.**
> Mỗi bài ghi rõ: Mục tiêu · Đầu vào · Yêu cầu · Tiêu chí đạt.

---

## Level 1 — Hiểu khái niệm

### E1. Sắp xếp vòng đời
- **Mục tiêu:** nhớ thứ tự và biết ai gọi mỗi hook.
- **Đầu vào:** các sự kiện bị xáo trộn: `afterPropertiesSet` · `@PostConstruct` · constructor · `setApplicationContext` · `postProcessAfterInitialization` · `@Autowired` setter · `setBeanName` · `initMethod` · `postProcessBeforeInitialization` · `ApplicationReadyEvent` · `@PreDestroy`.
- **Yêu cầu:** sắp đúng thứ tự cho một singleton bean. Đánh dấu hook nào **do một BeanPostProcessor gọi**. Ở hook nào bean đã là proxy?
- **Tiêu chí đạt:** thứ tự đúng; chỉ ra `ApplicationContextAware` và `@PostConstruct` đến từ BPP; chỉ `ApplicationReadyEvent` mới thấy proxy.

### E2. JDK hay CGLIB?
- **Mục tiêu:** dự đoán kiểu proxy và hệ quả.
- **Đầu vào:** `interface PaymentService`, `class StripePaymentService implements PaymentService` có `@Transactional`.
- **Yêu cầu:** với mỗi cấu hình, cho biết kiểu proxy và `@Autowired StripePaymentService s;` có chạy không:
  1. Spring Framework thuần, `@EnableTransactionManagement` mặc định.
  2. Spring Boot 3 mặc định.
  3. Spring Boot 3 với `spring.aop.proxy-target-class=false`.
  4. Như (2) nhưng `StripePaymentService` là `final`.
- **Tiêu chí đạt:** 4/4 đúng, với (4) nêu đúng lỗi lúc khởi động.

### E3. Đọc stack trace
- **Mục tiêu:** nhận ra một lời gọi có đi qua proxy không.
- **Đầu vào:** hai stack trace rút gọn khi exception ném trong `saveItems()`:
  ```text
  (A)                                               (B)
  at OrderService.saveItems(OrderService.java:40)   at OrderService.saveItems(OrderService.java:40)
  at OrderService.placeOrder(OrderService.java:25)  at ...ReflectiveMethodInvocation.proceed
  at ...ReflectiveMethodInvocation.proceed          at ...TransactionInterceptor.invoke
  at ...TransactionInterceptor.invoke               at ...CglibAopProxy$DynamicAdvisedInterceptor.intercept
  at ...CglibAopProxy$DynamicAdvisedInterceptor...  at OrderService$$SpringCGLIB$$0.saveItems
  at OrderService$$SpringCGLIB$$0.placeOrder        at OrderController.create(OrderController.java:18)
  at OrderController.create(OrderController.java:18)
  ```
  `saveItems` có `@Transactional(propagation = REQUIRES_NEW)`.
- **Yêu cầu:** trong trường hợp nào `REQUIRES_NEW` có hiệu lực? Giải thích dựa trên các frame.
- **Tiêu chí đạt:** chỉ ra (A) là self-invocation (`placeOrder` → `saveItems` không qua proxy).

### E4. Scope
- **Mục tiêu:** dự đoán số instance.
- **Đầu vào:** `@Scope("prototype") class ReportBuilder`; `@Service class ReportService { @Autowired ReportBuilder builder; ... }` (singleton). Controller gọi `reportService.build()` 1.000 lần, mỗi lần `builder.reset(); builder.add(...)`.
- **Yêu cầu:** có bao nhiêu `ReportBuilder` được tạo? Có vấn đề gì khi 50 request song song? Ba cách sửa.
- **Tiêu chí đạt:** đúng 1 instance; nêu race condition; 3 cách hợp lệ.

---

## Level 2 — Áp dụng

### E5. Chạy lab
- **Mục tiêu:** thấy vòng đời và hai loại proxy.
- **Đầu vào:** [lab/](./lab/README.md) bước 1–3.
- **Yêu cầu:**
  1. Trước khi chạy, viết thứ tự 13 sự kiện bạn dự đoán. Chạy, so sánh.
  2. Chạy với `-Dlab.cglib=true`. Ghi lại tên class proxy và `instanceof` thay đổi thế nào.
  3. Giải thích 3 dòng `WARN ... not eligible for getting processed by all BeanPostProcessors` trong log. Bean nào bị ảnh hưởng, vì sao?
- **Tiêu chí đạt:** giải thích (3) gắn với việc `TimingProxyPostProcessor` phụ thuộc vào `LifecycleLog` và `CallCounter`.

### E6. Sửa self-invocation
- **Mục tiêu:** làm cho lời gọi nội bộ đi qua proxy.
- **Đầu vào:** `class OrderService { public void placeOrder(id) { audit(id); } public void audit(id) {...} }`, interceptor ghi tên method.
- **Yêu cầu:** viết 3 test cho 3 cách: tách bean, tự inject qua `ObjectProvider`, `AopContext.currentProxy()`. Mỗi test assert interceptor ghi `["placeOrder", "audit"]`. Xếp hạng 3 cách.
- **Tiêu chí đạt:** 3 test xanh; xếp hạng có lý do.

### E7. Một BeanPostProcessor hữu ích
- **Mục tiêu:** viết BPP thật cho nhu cầu hạ tầng.
- **Đầu vào:** đội vận hành muốn mọi `DataSource` trong mọi service được bọc để log cảnh báo khi `getConnection()` chờ > 100ms.
- **Yêu cầu:** viết `SlowConnectionBeanPostProcessor` bọc mọi bean kiểu `DataSource` bằng JDK proxy (interface `DataSource`), đo thời gian `getConnection()`. Test với một DataSource giả chậm 150ms. Vì sao BPP này nên `static` và không inject `DataSource` vào constructor?
- **Tiêu chí đạt:** test chứng minh cảnh báo khi > 100ms, không cảnh báo khi nhanh; giải thích đúng về tạo sớm.

---

## Level 3 — Tình huống thực tế

### E8. "Audit không còn transaction sau khi thêm metrics"
- **Mục tiêu:** điều tra một bug proxy thật.
- **Đầu vào:**
  - Tuần trước mọi thứ chạy đúng. Commit mới thêm `MetricsBeanPostProcessor` (BPP) với constructor `MetricsBeanPostProcessor(MeterRegistry registry, AuditService auditService)` để ghi audit khi phát hiện bean chậm.
  - Từ đó: `AuditService.record()` có `@Transactional` nhưng khi exception, dữ liệu audit **không rollback**; log khởi động có thêm `Bean 'auditService' of type [AuditService] is not eligible for getting processed by all BeanPostProcessors (for example: not eligible for auto-proxying)`.
  - `AuditService` không đổi gì.
- **Yêu cầu:**
  1. Giải thích từng bước vì sao `AuditService` mất transaction.
  2. Cách xác minh nhanh trong 2 phút (không đọc toàn bộ code).
  3. Hai cách sửa và chọn một.
  4. Đề xuất một kiểm tra tự động để lần sau phát hiện trước khi merge.
- **Tiêu chí đạt:** chuỗi nhân quả đúng (BPP tạo sớm → kéo `auditService` tạo sớm → `AbstractAutoProxyCreator` chưa đăng ký/chưa áp dụng → không proxy); có cách xác minh bằng `AopUtils.isAopProxy`.

---

## 🏆 Challenge (tùy chọn)

- Tạo một vòng phụ thuộc A ↔ B (field injection) trong đó A có `@Timed`, bật `spring.main.allow-circular-references=true` (hoặc dùng `AnnotationConfigApplicationContext` thuần với `setAllowCircularReferences(true)`). Cài `SmartInstantiationAwareBeanPostProcessor.getEarlyBeanReference` để B nhận được proxy của A. Điều gì xảy ra nếu bạn chỉ tạo proxy ở `postProcessAfterInitialization`? (Gợi ý: `BeanCurrentlyInCreationException` "… has been injected into other beans … in its raw version …".)
- Đo chi phí một lời gọi qua JDK proxy, CGLIB proxy và gọi trực tiếp bằng JMH ([PERF-04](../../performance/04-jmh-microbenchmark/README.md)). Chênh lệch có đáng kể so với một truy vấn DB 2ms không?

---
➡️ Đáp án: [solutions.md](./solutions.md)
