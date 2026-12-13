# ARCH-02 · Đáp án — Bean lifecycle & proxies (JDK vs CGLIB)

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

1. constructor
2. `@Autowired` setter *(do `AutowiredAnnotationBeanPostProcessor` — một `InstantiationAwareBeanPostProcessor` — trong bước populate)*
3. `setBeanName`
4. `postProcessBeforeInitialization` — trong đó:
   - `setApplicationContext` *(BPP: `ApplicationContextAwareProcessor`)*
   - `@PostConstruct` *(BPP: `CommonAnnotationBeanPostProcessor`)*
5. `afterPropertiesSet`
6. `initMethod`
7. `postProcessAfterInitialization` *(BPP: `AbstractAutoProxyCreator` tạo proxy ở đây)*
8. `ApplicationReadyEvent` *(sau khi mọi singleton xong)*
9. `@PreDestroy` *(khi đóng context; do `CommonAnnotationBeanPostProcessor` với vai trò `DestructionAwareBeanPostProcessor`)*

Bean là proxy **từ sau bước 7**. Trong mọi hook từ 1 tới 6 (kể cả `@PostConstruct`), `this` là object thật. Chỉ `ApplicationReadyEvent` (và mọi lời gọi từ bên ngoài sau khởi động) đi qua proxy.
</details>

### E2
<details><summary>Xem đáp án</summary>

1. **JDK dynamic proxy** (Spring thuần: `proxyTargetClass=false` mặc định, class có interface). `@Autowired StripePaymentService s` → **lỗi khởi động** `BeanNotOfRequiredTypeException … but was actually of type 'jdk.proxy2.$ProxyNN'` (proxy chỉ implement `PaymentService`).
2. **CGLIB** (Boot đặt `spring.aop.proxy-target-class=true`). Inject theo class chạy được.
3. **JDK proxy** → lỗi như (1).
4. CGLIB không subclass được class `final` → **lỗi khởi động** `AopConfigException: Could not generate CGLIB subclass of class StripePaymentService: Common causes of this problem include using a final class or a non-visible class` (bọc trong `BeanCreationException`). Sửa: bỏ `final`, hoặc inject theo interface + `proxy-target-class=false`.
</details>

### E3
<details><summary>Xem đáp án</summary>

**(B)** có hiệu lực: `OrderController.create` gọi `OrderService$$SpringCGLIB$$0.saveItems` — tức gọi **qua proxy** — và ngay trên đó là `CglibAopProxy…intercept` → `TransactionInterceptor.invoke` → `saveItems` thật. Transaction interceptor được áp cho `saveItems`.

**(A)** không: proxy chặn `placeOrder` (frame `$$SpringCGLIB$$0.placeOrder` → `TransactionInterceptor`), nhưng `placeOrder` gọi `saveItems` **trực tiếp** (frame `OrderService.saveItems` ngay trên `OrderService.placeOrder`, không có frame interceptor ở giữa) — self-invocation. `saveItems` chạy trong transaction của `placeOrder` (nếu có), `REQUIRES_NEW` bị bỏ qua.

Quy tắc đọc: giữa hai frame của cùng một bean, nếu **không** có `…Interceptor.invoke`/`proceed` thì lời gọi không đi qua proxy.
</details>

### E4
<details><summary>Xem đáp án</summary>

**1 instance** — prototype được tạo khi `ReportService` (singleton) được inject, một lần duy nhất.

50 request song song cùng dùng **một** `ReportBuilder` có state → `reset()`/`add()` đan xen → báo cáo của người này chứa dữ liệu người khác, hoặc `ConcurrentModificationException`. Bug kiểu này thường chỉ lộ dưới tải.

Sửa:
1. `ObjectProvider<ReportBuilder> builders` → `builders.getObject()` mỗi lần build (rõ ràng nhất).
2. `@Lookup protected abstract ReportBuilder newBuilder();` (method injection — Spring override bằng CGLIB).
3. Không biến `ReportBuilder` thành bean: `new ReportBuilder()` trong method — builder có state theo lần gọi thường **không nên là bean**.

(Scoped proxy `proxyMode = TARGET_CLASS` cho prototype tạo instance mới cho **mỗi lời gọi method** — `reset()` và `add()` sẽ chạy trên hai instance khác nhau → sai theo kiểu khác.)
</details>

### E5
<details><summary>Xem đáp án</summary>

**Kết quả của người soạn** (JDK 21.0.10, Spring Framework 6.2 qua Boot 3.5.4):

```text
getBean trả về : JDK dynamic proxy ($Proxy38)
instanceof LifecycleBean? false · instanceof Greeter? true
   1. constructor (instantiate)
   2. @Autowired setter (populate properties)
   3. BeanNameAware.setBeanName(lifecycleBean)
   4. BeanFactoryAware.setBeanFactory
   5. ApplicationContextAware.setApplicationContext
   6. BeanPostProcessor.before (bean là LifecycleBean)
   7. @PostConstruct
   8. InitializingBean.afterPropertiesSet
   9. @Bean(initMethod)
   10. BeanPostProcessor.after → trả về PROXY JDK dynamic proxy ($Proxy38)
   D1. @PreDestroy
   D2. DisposableBean.destroy
   D3. @Bean(destroyMethod)
```
Với `-Dlab.cglib=true`: `CGLIB subclass (LifecycleBean$$SpringCGLIB$$0)`, `instanceof LifecycleBean? true`.

Dự đoán hay sai: `ApplicationContextAware` (5) đến **sau** `BeanFactoryAware` (4) và trước BPP của lab (6) — vì nó cũng là một BPP (`ApplicationContextAwareProcessor`) được đăng ký trước mọi BPP người dùng. `@PostConstruct` (7) đến *sau* BPP của lab (6) dù `CommonAnnotationBeanPostProcessor` là `PriorityOrdered`: khi đăng ký BPP, `PostProcessorRegistrationDelegate` **đăng ký lại các BPP "nội bộ"** (những cái implement `MergedBeanDefinitionPostProcessor` — gồm `CommonAnnotationBeanPostProcessor` và `AutowiredAnnotationBeanPostProcessor`) xuống **cuối** danh sách, sau mọi BPP người dùng. Bài học: đừng viết code phụ thuộc vào thứ tự giữa BPP của bạn và `@PostConstruct`.

**3 dòng WARN:** `TimingProxyPostProcessor` là BPP có hai dependency `LifecycleLog` và `CallCounter`, và nó là `@Bean` trong `LabConfig`. Để tạo BPP, Spring phải tạo trước `lifecycleLog`, `callCounter` — và `labConfig` (vì hai `@Bean` kia là instance method của nó). Ba bean này được tạo **trước khi** các BPP khác được đăng ký → "not eligible for getting processed by all BeanPostProcessors". Trong lab vô hại (chúng không cần proxy); với `@Transactional` service thì đó là bug E8. Muốn hết cảnh báo cho `labConfig`: tách `LifecycleLog`/`CallCounter` thành `static @Bean`, hoặc BPP lấy chúng lười qua `ObjectProvider`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/.../SelfInvocationSolutionTest.java`](./lab/solutions/lab/architecture/proxies/solutions/SelfInvocationSolutionTest.java) — 3 test xanh, mỗi test ghi `["placeOrder", "audit"]`.

Xếp hạng:
1. **Tách bean** (`AuditWriter`) — không phụ thuộc cơ chế proxy, dễ đọc, dễ test; thường còn đúng về trách nhiệm (audit là việc riêng).
2. **Tự inject qua `ObjectProvider<Self>`** — giữ code trong một class; nhưng tạo vòng phụ thuộc với chính mình (phải lười: `ObjectProvider`/`@Lazy`), người đọc dễ bối rối "sao lại gọi chính mình qua provider".
3. **`AopContext.currentProxy()`** — code nghiệp vụ biết về Spring AOP, cần `exposeProxy=true` (thêm chi phí `ThreadLocal` mỗi lời gọi), ném `IllegalStateException` nếu chạy ngoài proxy (unit test thuần).
</details>

### E7
<details><summary>Xem đáp án</summary>

Lời giải: [`lab/solutions/.../SlowConnectionSolutionTest.java`](./lab/solutions/lab/architecture/proxies/solutions/SlowConnectionSolutionTest.java) — `ordersDs` (150ms) bị cảnh báo, `reportingDs` (5ms) không.

Điểm chính:
- Bọc bằng **JDK proxy theo interface `DataSource`** — không cần biết class thật (Hikari, Druid…), không bị chặn bởi class `final`.
- Unwrap `InvocationTargetException` → caller nhận đúng `SQLException`.
- **`static @Bean`**: `@Bean` method không static buộc Spring tạo `Config` trước để gọi method → `Config` và mọi thứ nó cần bị tạo sớm.
- **Không inject `DataSource` vào BPP**: DataSource sẽ bị tạo sớm **trước khi** BPP này tồn tại → chính DataSource đó **không được bọc** (và không được các BPP khác xử lý). BPP nên chỉ phụ thuộc cấu hình đơn giản (ngưỡng), hoặc dùng `ObjectProvider` lấy lười lúc cần.

Thực tế: Hikari đã có metric `hikaricp_connections_acquire_seconds` và `leakDetectionThreshold`; BPP kiểu này hữu ích cho pool không có metric, hoặc để thêm tag/logging thống nhất cho mọi service.
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**1. Chuỗi nhân quả:**
1. Spring đăng ký BPP **trước** mọi bean thường, theo nhóm `PriorityOrdered` → `Ordered` → còn lại. `AbstractAutoProxyCreator` (tạo proxy cho `@Transactional`) là một BPP trong số đó.
2. Để tạo `MetricsBeanPostProcessor`, Spring phải resolve constructor args: `MeterRegistry` và **`AuditService`** → `auditService` được tạo **ngay lúc đó**, khi danh sách BPP còn chưa đầy đủ (proxy creator có thể chưa được đăng ký, hoặc các advisor transaction chưa sẵn sàng).
3. `auditService` đi qua vòng đời với **các BPP đã có tới lúc đó** — không có bước tạo proxy transaction → nó được lưu là **object thật**.
4. Mọi nơi inject `AuditService` nhận object thật → `@Transactional` không có tác dụng → không rollback. Spring chỉ báo bằng một dòng log `not eligible for getting processed by all BeanPostProcessors`.

**2. Xác minh nhanh:**
- Grep log khởi động: dòng `not eligible…` nêu đúng `auditService` (đã có trong đầu vào).
- Trong một test/endpoint debug: `AopUtils.isAopProxy(ctx.getBean(AuditService.class))` → `false` (trước commit: `true`). Hoặc breakpoint trong `record()`: stack không có `TransactionInterceptor`.

**3. Sửa:**
- (a) **BPP không phụ thuộc `AuditService` trực tiếp**: inject `ObjectProvider<AuditService>` và gọi `getObject()` lúc cần (lần đầu ghi audit, khi mọi BPP đã sẵn sàng). Đồng thời đổi `@Bean` của BPP sang `static`.
- (b) Bỏ logic audit khỏi BPP: BPP chỉ đánh dấu/phát `ApplicationEvent`, một listener bình thường (bean thường, được proxy đầy đủ) ghi audit.
- Chọn (b) nếu có thể — BPP là hạ tầng, nên phụ thuộc càng ít càng tốt; (a) là sửa nhanh hợp lệ.

**4. Kiểm tra tự động:**
- Test khởi động context (`@SpringBootTest`) assert `AopUtils.isAopProxy(bean)` cho các bean có `@Transactional` — hoặc tổng quát: quét mọi bean có annotation `@Transactional` ở class/method và assert là AOP proxy.
- Hoặc một test bắt log khởi động (OutputCaptureExtension) và fail nếu có `not eligible for getting processed by all BeanPostProcessors` với bean ngoài danh sách cho phép.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Constructor → populate (`@Autowired`, `@Value`) → `BeanNameAware`/`BeanClassLoaderAware`/`BeanFactoryAware` → BPP before (`ApplicationContextAware` do `ApplicationContextAwareProcessor`; `@PostConstruct` do `CommonAnnotationBeanPostProcessor`) → `afterPropertiesSet` → init-method → BPP after (proxy). Đóng: `@PreDestroy` → `destroy()` → destroy-method.
2. Ở `postProcessAfterInitialization` của `AbstractAutoProxyCreator`. Ngoại lệ: bean nằm trong vòng phụ thuộc — proxy được tạo sớm qua `getEarlyBeanReference` (SmartInstantiationAwareBeanPostProcessor) để bean kia nhận proxy thay vì object thô.
3. JDK: `java.lang.reflect.Proxy`, implement interface, chỉ chặn method của interface, không `instanceof` class gốc. CGLIB: subclass sinh lúc runtime, chặn mọi method override được, `instanceof` class gốc, cần class/method không final. Boot mặc định CGLIB (`spring.aop.proxy-target-class=true`) để inject theo class không vỡ.
4. CGLIB chặn bằng override; JVM cấm override `final` → CGLIB bỏ qua method đó → lời gọi chạy code gốc trên **object proxy** → không interceptor nào chạy; object proxy được tạo bằng Objenesis không qua constructor nên mọi field của nó mặc định (`null`) → field đọc ra `null`.
5. Mọi dependency của BPP bị tạo sớm, trước khi các BPP khác (kể cả proxy creator) sẵn sàng → bean đó không được post-process đầy đủ → không có proxy transaction. Phòng: `@Bean` BPP là `static`; BPP phụ thuộc tối thiểu, dùng `ObjectProvider` để lấy lười; theo dõi log `not eligible…`.
</details>
