---
id: ARCH-02
title: "Bean lifecycle & proxies (JDK vs CGLIB)"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-01]
related_lessons: [ARCH-01, ARCH-03, JVM-03]
related_existing: []
last_updated: 2026-12-13
---

# ARCH-02 · Bean lifecycle & proxies (JDK vs CGLIB)

> **TL;DR** — Mỗi singleton bean đi qua một chuỗi cố định: **instantiate → populate (inject) → Aware callbacks → `BeanPostProcessor.before` (gồm `@PostConstruct`) → `afterPropertiesSet` → init-method → `BeanPostProcessor.after`**. Bước cuối là nơi `@Transactional`, `@Async`, `@Cacheable`, `@Aspect` **thay bean bằng một proxy**: container lưu và inject proxy, không phải object gốc. Lab ghi đúng 10 bước khởi tạo và 3 bước hủy theo thứ tự đó. Proxy có hai kiểu. **JDK dynamic proxy** (`java.lang.reflect.Proxy`) chỉ implement interface, nên bean không còn là `instanceof` class gốc. **CGLIB** tạo subclass lúc runtime; Spring Boot dùng mặc định kiểu này (`spring.aop.proxy-target-class=true`). CGLIB **không override được** method `final`: lời gọi chạy thẳng trên object proxy, mà field của object proxy chưa bao giờ được khởi tạo. Lab ra `"100 null"` thay vì `"100 VND"`, interceptor chạy 0 lần. Class `final` (kể cả record) thì không tạo được CGLIB proxy. Lời gọi `this.method()` bên trong bean **không đi qua proxy** (self-invocation): lab đếm được interceptor chỉ chạy 1 lần cho 2 method.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |
| **Tiên quyết** | [ARCH-01](../01-spring-boot-autoconfiguration/README.md) |

**Phạm vi bắt buộc**
- lifecycle: instantiate → populate → aware → init → proxy
- BeanPostProcessor
- scope
- JDK dynamic proxy vs CGLIB

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- AOP proxy được tạo ở bước nào? → §3.2, lab bước 1
- Vì sao final class/method không proxy được? → §3.4, lab bước 3

**Ý tưởng lab / demo**
- In log toàn bộ lifecycle của 1 bean; tự viết proxy bằng java.lang.reflect.Proxy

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

Bốn bug "không thể xảy ra" mà team Spring nào cũng gặp:

1. **`@Transactional` không rollback.** Method `placeOrder()` gọi `this.saveItems()` có `@Transactional(propagation = REQUIRES_NEW)` — transaction mới không bao giờ được mở.
2. **`NullPointerException` trong một method không thể null.** Field `repository` được inject qua constructor, chắc chắn khác null — nhưng trong method `public final void sync()` nó lại null.
3. **`BeanNotOfRequiredTypeException: Bean named 'paymentService' is expected to be of type 'PaymentServiceImpl' but was actually of type 'jdk.proxy2.$Proxy87'`.** Code inject theo class implementation, chạy được cho tới khi ai đó thêm `@Async`.
4. **Log khởi động có dòng `Bean 'auditService' … is not eligible for getting processed by all BeanPostProcessors (for example: not eligible for auto-proxying)`** — và đúng là `@Transactional` trên `auditService` không có tác dụng.

Cả bốn đều giải thích được bằng hai ý: **bean bạn nhận là proxy, được tạo ở bước cuối vòng đời**, và **proxy được tạo bằng một trong hai cơ chế với giới hạn khác nhau**.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: thư ký đứng trước cửa phòng giám đốc.** Container tạo ra giám đốc (object thật), trang bị đủ đồ (inject), cho nhận việc (init) — rồi đặt **một thư ký** (proxy) ngồi trước cửa. Từ đó mọi người bên ngoài chỉ nói chuyện với thư ký: thư ký mở transaction, ghi sổ, rồi chuyển lời vào trong. Nhưng khi giám đốc **tự nói với chính mình** (`this.saveItems()`), thư ký không nghe thấy gì. Và nếu một việc được đánh dấu "chỉ giám đốc mới được làm" (`final`), thư ký **không được phép nhận** — nhưng vì người ngoài vẫn gõ cửa phòng thư ký, thư ký tự làm việc đó bằng ngăn kéo rỗng của mình (field null).

```mermaid
flowchart TD
    A["1. Instantiate<br/>constructor / factory method"] --> B["2. Populate<br/>@Autowired field/setter, @Value"]
    B --> C["3-4. Aware<br/>BeanNameAware, BeanFactoryAware"]
    C --> D["5-6. BeanPostProcessor.before<br/>ApplicationContextAware, @PostConstruct<br/>(đều do BPP nội bộ gọi)"]
    D --> E["8. InitializingBean.afterPropertiesSet"]
    E --> F["9. @Bean(initMethod)"]
    F --> G["10. BeanPostProcessor.after<br/>AbstractAutoProxyCreator: @Transactional, @Async,<br/>@Cacheable, @Aspect → TRẢ VỀ PROXY"]
    G --> H["Container lưu PROXY<br/>→ mọi nơi được inject proxy"]
    H --> I["Đóng context: @PreDestroy → DisposableBean.destroy → destroyMethod<br/>(chỉ singleton — prototype không có destroy callback)"]
```

**Chỗ ẩn dụ không còn đúng:** thư ký thật thì là một người khác. Với CGLIB, "thư ký" là một **subclass** của chính giám đốc — một object có đủ field như giám đốc nhưng tất cả đều rỗng, vì Spring tạo nó mà không gọi constructor (Objenesis). Đó là lý do bug số 2.

---

## 3. Cơ chế bên trong

### 3.1 Vòng đời chi tiết

Phần lõi nằm trong `AbstractAutowireCapableBeanFactory.doCreateBean()`:

| Bước | Ai thực hiện | Hook bạn dùng được |
| :--- | :--- | :--- |
| 0. (trước khi tạo) | `InstantiationAwareBeanPostProcessor.postProcessBeforeInstantiation` | có thể trả về object thay thế, bỏ qua mọi bước sau (hiếm) |
| 1. **Instantiate** | `createBeanInstance` — constructor (chọn constructor để autowire) hoặc `@Bean` method | constructor |
| — | `MergedBeanDefinitionPostProcessor` | `AutowiredAnnotationBeanPostProcessor` quét `@Autowired`/`@Value`, `CommonAnnotationBeanPostProcessor` quét `@PostConstruct`/`@Resource` |
| — | đăng ký *early singleton reference* | chỉ có ý nghĩa khi có circular reference (§3.3) |
| 2. **Populate** | `populateBean` → `postProcessProperties` | `@Autowired` field/setter, `@Value`, `@Resource` |
| 3–4. **Aware (cơ bản)** | `invokeAwareMethods` | `BeanNameAware`, `BeanClassLoaderAware`, `BeanFactoryAware` |
| 5–7. **BPP before** | mọi `BeanPostProcessor.postProcessBeforeInitialization` | `ApplicationContextAware`, `EnvironmentAware`… (do `ApplicationContextAwareProcessor`); `@PostConstruct` (do `CommonAnnotationBeanPostProcessor`) |
| 8–9. **Init** | `invokeInitMethods` | `InitializingBean.afterPropertiesSet()` rồi `initMethod` |
| 10. **BPP after** | mọi `postProcessAfterInitialization` | **tạo proxy** (`AbstractAutoProxyCreator`) |
| — | `registerDisposableBeanIfNecessary` | ghi nhận destroy callbacks |
| sau khi mọi singleton xong | `SmartInitializingSingleton.afterSingletonsInstantiated`, `SmartLifecycle.start()`, `ContextRefreshedEvent`, (Boot) `ApplicationReadyEvent` | việc cần **mọi** bean đã sẵn sàng (khởi động consumer, warm cache) |
| đóng context | `@PreDestroy` → `DisposableBean.destroy()` → `destroyMethod` | giải phóng tài nguyên |

Ghi chú:
- `@Bean` không khai báo `destroyMethod` vẫn tự gọi `close()`/`shutdown()` nếu class có (destroy method được *suy luận*) — đóng pool, client HTTP.
- **Ở `@PostConstruct` bạn đang ở trong object thật, chưa có proxy.** Gọi một method `@Transactional` của chính mình từ `@PostConstruct` không có transaction (đã là self-invocation, và proxy còn chưa tồn tại). Việc cần proxy/transaction lúc khởi động → `ApplicationReadyEvent` hoặc `SmartInitializingSingleton`.

### 3.2 `BeanPostProcessor` và câu trả lời "AOP proxy được tạo ở bước nào?"

`BeanPostProcessor` (BPP) là hook cho **từng bean instance**: nhận object, trả về object — có thể là chính nó hoặc một object khác (proxy). Khác với `BeanFactoryPostProcessor` (BFPP) — chạy **một lần, trước khi tạo bean nào**, sửa *bean definition* (ví dụ `PropertySourcesPlaceholderConfigurer` thay `${...}`, `ConfigurationClassPostProcessor` đọc `@Configuration`).

Mọi tính năng "khai báo bằng annotation" có hành vi lúc gọi (`@Transactional`, `@Async`, `@Cacheable`, `@Retryable`, `@Validated` ở mức method, `@Aspect`) đều đi qua **`AbstractAutoProxyCreator`** — một BPP. Trong `postProcessAfterInitialization`, nó tìm các *advisor* áp dụng cho class của bean; nếu có, nó bọc bean trong proxy và **trả proxy về cho container**. Do đó:

- **AOP proxy được tạo ở bước BPP *after initialization*** — sau `@PostConstruct` và init-method. Trường hợp ngoại lệ: khi bean nằm trong một **vòng phụ thuộc** (A cần B, B cần A), proxy có thể được tạo *sớm* trong `getEarlyBeanReference` để B nhận được proxy của A dù A chưa init xong. Spring Boot 2.6+ **cấm circular reference mặc định** (`spring.main.allow-circular-references=false`) một phần vì sự phức tạp này.
- BPP phải tồn tại **trước** các bean thường. Spring tạo mọi BPP sớm, theo `PriorityOrdered` → `Ordered` → còn lại. **Bean nào được inject vào một BPP cũng bị tạo sớm** — lúc đó chưa đủ BPP để xử lý nó → không được proxy. Đây là cảnh báo `not eligible for getting processed by all BeanPostProcessors` (lab in ra 3 dòng như vậy) và là bug số 4 ở §1. Quy tắc: khai báo `@Bean` của BPP là `static`, BPP chỉ phụ thuộc vào thứ tối thiểu (dùng `ObjectProvider` để lấy lười).

### 3.3 Scope

| Scope | Số instance | Destroy callback | Ghi chú |
| :--- | :--- | :--- | :--- |
| `singleton` (mặc định) | 1 / container | có | **dùng chung giữa mọi thread** → phải thread-safe, không giữ state theo request |
| `prototype` | mỗi lần `getBean`/inject | **không** (container không theo dõi) | |
| `request`, `session`, `application` | theo HTTP request/session/ServletContext | có | chỉ trong web context |
| `websocket` | theo phiên WebSocket | có | |

**Prototype tiêm vào singleton được tạo đúng một lần** — lúc singleton được inject — và dùng mãi (lab: `prototypeInjectedIntoSingletonIsCreatedOnlyOnce`). Muốn instance mới mỗi lần: `ObjectProvider<T>.getObject()`, `@Lookup` method, hoặc **scoped proxy** (`@Scope(value = "prototype", proxyMode = ScopedProxyMode.TARGET_CLASS)`). Scoped proxy là một proxy khác nữa: mỗi lời gọi method nó hỏi container lấy instance đúng scope — đó là cách bean `request`-scoped được inject an toàn vào singleton.

### 3.4 JDK dynamic proxy vs CGLIB — và vì sao `final` không proxy được

| | JDK dynamic proxy | CGLIB |
| :--- | :--- | :--- |
| Cơ chế | `java.lang.reflect.Proxy.newProxyInstance(loader, interfaces, handler)` — JVM sinh class `$ProxyNN` **implement các interface** | sinh **subclass** của class bean lúc runtime (`Foo$$SpringCGLIB$$0`), override method để gọi interceptor |
| Yêu cầu | bean phải implement ≥ 1 interface; chỉ method của interface bị chặn | class không `final`; method không `final`/`private`/`static` |
| `instanceof` class gốc | **không** (chỉ instanceof interface) | có |
| Tạo instance proxy | không có field của target | dùng **Objenesis**: cấp phát object subclass **không gọi constructor** → mọi field của *object proxy* = giá trị mặc định (`null`, `0`) |
| Thư viện | JDK | `org.springframework.cglib` (CGLIB được Spring repackage sẵn trong `spring-core`) |
| Class sinh ra nạp vào | class loader của interface | class loader của class bean (xem [JVM-03](../../java-jvm/03-class-loading/README.md); mỗi proxy class chiếm Metaspace) |

Spring chọn thế nào: `ProxyFactory` với `proxyTargetClass=false` + có interface → JDK; ngược lại CGLIB. **Spring Boot đặt `spring.aop.proxy-target-class=true` từ 2.0** → mặc định **CGLIB cho mọi thứ**, kể cả bean có interface — để tránh bug số 3 (inject theo class implementation). Lab cho cùng một bean: `JDK dynamic proxy ($Proxy38)` → `instanceof LifecycleBean? false`; bật `-Dlab.cglib=true` → `CGLIB subclass (LifecycleBean$$SpringCGLIB$$0)` → `true`.

**Vì sao `final` không proxy được — từng bước:**
1. CGLIB chặn lời gọi bằng cách **override** method trong subclass, chèn interceptor rồi gọi `target.method()`.
2. JVM cấm override method `final` (và cấm subclass class `final` — kiểm tra lúc nạp class, ném `VerifyError`/`IncompatibleClassChangeError`). CGLIB biết điều này nên **bỏ qua** method final và báo lỗi với class final (`AopConfigException: Could not generate CGLIB subclass of class ...: Common causes of this problem include using a final class or a non-visible class`).
3. Method final vẫn được *kế thừa* bởi subclass. Khi bên ngoài gọi `proxy.finalQuote()`, JVM chạy **code gốc trên object proxy** (không phải trên target). Không interceptor nào chạy (lab: 0 lần) — mất transaction/cache/async.
4. Code gốc đọc `this.currency` — nhưng `this` là object proxy, được tạo bằng Objenesis không qua constructor → `currency = null`. Lab: `"100 null"`. Với field là repository → **NPE** (bug số 2).
5. `private` method: không override được (không nhìn thấy) — tương tự final. `static`: không thuộc instance.

JDK proxy có giới hạn khác: chỉ method khai báo trong interface; gọi method public không có trong interface từ bên ngoài là không thể (kiểu proxy không có method đó).

Các dạng "final ngầm" hay gặp: **Kotlin** (class/method final mặc định → cần plugin `kotlin-spring`/all-open), **Java record** (luôn final), class `sealed`/`final` theo thói quen "effective Java". Nếu một class cần proxy theo class → không đánh `final`; hoặc cho nó implement interface và dùng JDK proxy.

### 3.5 Self-invocation

Proxy là một object **khác** bao quanh target. Khi interceptor gọi `target.placeOrder()`, bên trong `placeOrder`, `this` là **target**, không phải proxy. `this.saveItems()` đi thẳng vào target → không qua interceptor. Lab: `proxy.quote(100)` (gọi nội bộ `format`) → interceptor chạy **1** lần; `proxy.format(100)` từ ngoài → chạy thêm 1 lần.

Sửa (lời giải E6, từ tốt tới kém):
1. **Tách method ra bean khác** — rõ ràng nhất, đúng trách nhiệm.
2. **Tự inject chính mình** qua `ObjectProvider<Self>` / `@Lazy Self self` — container trả về proxy.
3. `AopContext.currentProxy()` với `exposeProxy=true` (`@EnableAspectJAutoProxy(exposeProxy = true)`) — gắn chặt code vào Spring AOP.
4. Dùng AspectJ weaving (compile-time/load-time) thay proxy — chặn được cả self-invocation và method final, nhưng thêm độ phức tạp build.

[ARCH-03](../03-transactional-pitfalls/README.md) đi sâu vào hệ quả với `@Transactional`.

---

## 4. Code minh họa

### 4.1 Proxy thủ công = thứ Spring làm cho bạn

```java
// JDK dynamic proxy — rút gọn từ lab/HandmadeProxy.java
InvocationHandler h = (proxy, method, args) -> {
    long t0 = System.nanoTime();
    try {
        return method.invoke(target, args);
    } catch (InvocationTargetException e) {
        throw e.getCause();                 // ❗ không unwrap → caller nhận exception lạ
    } finally {
        sink.accept(method.getName() + " took " + (System.nanoTime() - t0) / 1_000 + "µs");
    }
};
Greeter proxied = (Greeter) Proxy.newProxyInstance(loader, new Class<?>[]{Greeter.class}, h);
```

```java
// BPP tạo proxy ở bước "after init" — phiên bản thu nhỏ của AbstractAutoProxyCreator
@Override
public Object postProcessAfterInitialization(Object bean, String beanName) {
    if (!bean.getClass().isAnnotationPresent(Timed.class)) return bean;
    ProxyFactory pf = new ProxyFactory(bean);
    pf.setProxyTargetClass(proxyTargetClass);
    pf.addAdvice((MethodInterceptor) inv -> { counter.hit(); return inv.proceed(); });
    return pf.getProxy();                   // container lưu PROXY này
}
```

### 4.2 Sai / đúng

```java
// ❌ final → CGLIB bỏ qua, chạy trên object proxy có field null
@Service
public class SyncService {
    private final OrderRepository repo;
    public SyncService(OrderRepository repo) { this.repo = repo; }
    @Transactional public final void sync() { repo.findAll(); }   // NPE + không có transaction
}
// ✅ bỏ final
@Transactional public void sync() { repo.findAll(); }
```

```java
// ❌ inject theo class implementation — vỡ khi proxy là JDK proxy
@Autowired PaymentServiceImpl payment;
// ✅ inject theo interface (hoặc giữ CGLIB mặc định của Boot)
@Autowired PaymentService payment;
```

### 4.3 Legacy corner (Java 7 / JBoss)

- **Spring 3.x/4.x XML:** `<bean id="x" class="..." init-method="start" destroy-method="stop" scope="prototype"/>`; AOP bật bằng `<aop:aspectj-autoproxy proxy-target-class="true"/>` hoặc `<tx:annotation-driven proxy-target-class="true"/>`. **Mặc định của Spring thuần là JDK proxy** nếu có interface — khác Boot. Đó là lý do nhiều codebase Spring 3 có một interface cho mỗi service (`FooService` + `FooServiceImpl`).
- **Trước Spring 4.0, CGLIB proxy gọi constructor của class hai lần** (một cho target, một cho proxy) — constructor có side effect (mở connection, log) chạy hai lần. Spring 4.0 chuyển sang Objenesis (không gọi constructor). Spring trước 3.2 còn cần jar `cglib` riêng.
- `@PostConstruct` dùng `javax.annotation.PostConstruct` (có sẵn trong JDK ≤ 10; JDK 11 bỏ — cần `javax.annotation-api`). Spring 6 dùng `jakarta.annotation`.
- **EJB trên JBoss** có cùng bài toán: `@Stateless` bean được bọc bởi container proxy; gọi `this.method()` không áp `@TransactionAttribute(REQUIRES_NEW)`. Cách sửa của EJB: `sessionContext.getBusinessObject(MyBean.class).method()` — tương đương "tự inject chính mình".

---

## 5. Quan sát & đo đạc

Output lab (chi tiết [lab/README.md](./lab/README.md)):

```text
== Vòng đời của lifecycleBean (proxyTargetClass=false)
WARN ... Bean 'lifecycleLog' ... is not eligible for getting processed by all BeanPostProcessors (for example: not eligible for auto-proxying)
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

== CGLIB: self-invocation và method final
proxy.quote(100)      = 100 VND   interceptor chạy: 1 lần (quote gọi format nội bộ — format KHÔNG bị chặn)
proxy.format(100)     = 100 VND   interceptor chạy: 2
proxy.finalQuote(100) = 100 null   interceptor chạy: 2 (final: không chặn, field null)
```

(Với `-Dlab.cglib=true`: `CGLIB subclass (LifecycleBean$$SpringCGLIB$$0)`, `instanceof LifecycleBean? true`.)

| Câu hỏi | Cách kiểm tra |
| :--- | :--- |
| Bean này có phải proxy? kiểu gì? | `AopUtils.isAopProxy/isJdkDynamicProxy/isCglibProxy(bean)`; debugger: tên class `$Proxy`/`$$SpringCGLIB$$` |
| Lấy object thật sau proxy | `AopProxyUtils.getSingletonTarget(bean)` hoặc `((Advised) bean).getTargetSource()` |
| Advisor nào áp lên bean? | `((Advised) bean).getAdvisors()` |
| Bean nào bị tạo sớm, không được proxy? | tìm `not eligible for getting processed by all BeanPostProcessors` trong log khởi động |
| Thứ tự khởi tạo | `logging.level.org.springframework.beans.factory.support=DEBUG` (`Creating shared instance of singleton bean …`), Boot `/actuator/startup` |

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| CGLIB (mặc định Boot) | inject được theo class; không cần interface | không chặn `final`/`private`; class không được `final`; field rỗng trên object proxy | mặc định |
| JDK proxy | không sinh bytecode subclass; tôn trọng `final` class | chỉ interface; vỡ khi inject theo class | thư viện thiết kế theo interface, Spring thuần |
| AspectJ weaving | chặn cả self-invocation, final, private | build/agent phức tạp, khó debug | yêu cầu đặc biệt (domain object `@Configurable`) |
| `@PostConstruct` | đơn giản, chuẩn Jakarta | chạy trên object thật, chưa có proxy | khởi tạo nội bộ không cần transaction |
| `ApplicationReadyEvent` / `SmartLifecycle` | mọi bean và proxy đã sẵn sàng | phức tạp hơn | warm cache, start consumer, việc cần transaction |
| Interface cho mọi service | dễ thay thế/mocking kiểu cũ | boilerplate (`FooService`/`FooServiceImpl`) không cần thiết | khi thực sự có nhiều cài đặt |

**Không cần** tự viết BPP cho nhu cầu thông thường — dùng `@Aspect` hoặc annotation có sẵn. Viết BPP khi làm thư viện/hạ tầng (đăng ký metrics, wrapper cho mọi `DataSource`…).

---

## 7. Cạm bẫy production

1. **Method `final` trên bean có `@Transactional`/`@Cacheable`** — không có transaction + NPE do field null trên object proxy → không dùng `final` cho method public của bean được proxy; Kotlin dùng plugin `kotlin-spring`.
2. **Self-invocation** — `this.method()` bỏ qua proxy, `@Transactional(REQUIRES_NEW)`/`@Async`/`@Cacheable` bị lờ đi im lặng → tách bean (chi tiết [ARCH-03](../03-transactional-pitfalls/README.md)).
3. **Bean bị inject vào BeanPostProcessor** — tạo sớm, không được proxy, `@Transactional` mất tác dụng; dấu hiệu duy nhất là một dòng log INFO/WARN → BPP khai báo `static`, phụ thuộc qua `ObjectProvider`; grep log khởi động tìm `not eligible`.
4. **Gọi logic cần transaction trong `@PostConstruct`** — chưa có proxy → chạy không transaction, có thể ghi dở dang → chuyển sang `ApplicationReadyEvent`.
5. **Singleton giữ state theo request** — field `currentUser` trong `@Service` → dữ liệu người này lộ sang người khác dưới tải → state theo request đi qua tham số hoặc bean `request`-scoped.
6. **Prototype trong singleton** — tưởng mỗi lần một instance mới, thực ra dùng chung → `ObjectProvider`/scoped proxy.

---

## 8. Liên hệ thực tế công việc

- Grep codebase: `public final` trong class có `@Service`/`@Component`/`@Transactional`. Mỗi kết quả là một bug tiềm năng.
- Grep log khởi động production của service: `not eligible for getting processed by all BeanPostProcessors`. Bean nào bị liệt kê? Nó có annotation cần proxy không?
- Khi đọc stack trace, nhận diện các frame proxy: `CglibAopProxy$DynamicAdvisedInterceptor.intercept`, `ReflectiveMethodInvocation.proceed`, `TransactionInterceptor.invoke` — chúng cho biết lời gọi *đã* đi qua proxy. Không thấy chúng ở chỗ mong đợi → self-invocation.
- Với code Spring 3/4 trên JBoss: kiểm tra `proxy-target-class` trong XML — nó quyết định inject theo class có chạy được không.

---

## 9. Self-check — Explain-back

1. Liệt kê các bước vòng đời của một singleton bean theo thứ tự, và chỉ ra `@PostConstruct` và `ApplicationContextAware` được gọi bởi ai.
2. AOP proxy được tạo ở bước nào? Ngoại lệ nào khiến nó được tạo sớm hơn?
3. So sánh JDK dynamic proxy và CGLIB: cơ chế, yêu cầu, `instanceof`. Spring Boot mặc định dùng cái nào và vì sao?
4. Giải thích từng bước vì sao gọi một method `final` trên CGLIB proxy vừa không chạy interceptor vừa thấy field `null`.
5. Vì sao một bean được inject vào `BeanPostProcessor` có thể mất `@Transactional`? Phòng tránh thế nào?

---

## 10. Cheatsheet 1 trang

- Vòng đời: **constructor → @Autowired → BeanNameAware/BeanFactoryAware → BPP.before (ApplicationContextAware, @PostConstruct) → afterPropertiesSet → initMethod → BPP.after (proxy)** … đóng: **@PreDestroy → destroy() → destroyMethod**. Prototype: không có destroy.
- BFPP sửa *definition* trước khi tạo bean; BPP xử lý *instance*. Khai báo `@Bean` BPP/BFPP là `static`.
- `@Transactional`/`@Async`/`@Cacheable`/`@Aspect` = `AbstractAutoProxyCreator.postProcessAfterInitialization` → container lưu **proxy**.
- JDK: interface-only, `$ProxyNN`, không instanceof impl. CGLIB: subclass `$$SpringCGLIB$$`, Objenesis (không gọi constructor), không chặn `final`/`private`, không proxy class `final`/record. Boot: `spring.aop.proxy-target-class=true`.
- Self-invocation không qua proxy → tách bean / tự inject qua `ObjectProvider` / `AopContext.currentProxy()`.
- `@PostConstruct` chạy trên object thật, trước proxy → việc cần transaction đặt ở `ApplicationReadyEvent`.
- Log `not eligible for getting processed by all BeanPostProcessors` = bean bị tạo sớm, **không** được proxy.
- Kiểm tra: `AopUtils.isAopProxy/isCglibProxy/isJdkDynamicProxy`, `AopProxyUtils.getSingletonTarget`.

---

## 11. Tài liệu tham khảo

- [Spring Framework Reference — Customizing the Nature of a Bean (lifecycle callbacks, Aware)](https://docs.spring.io/spring-framework/reference/core/beans/factory-nature.html).
- [Spring Framework Reference — Container Extension Points (BeanPostProcessor, BeanFactoryPostProcessor)](https://docs.spring.io/spring-framework/reference/core/beans/factory-extension.html) — kể cả cảnh báo về bean được BPP tham chiếu.
- [Spring Framework Reference — Proxying Mechanisms](https://docs.spring.io/spring-framework/reference/core/aop/proxying.html) — JDK vs CGLIB, final method, self-invocation, `exposeProxy`.
- [Spring Framework Reference — Bean Scopes](https://docs.spring.io/spring-framework/reference/core/beans/factory-scopes.html) — scoped proxy, prototype trong singleton.
- Javadoc [`java.lang.reflect.Proxy`](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/lang/reflect/Proxy.html) và [JLS §8.4.3.3 final Methods](https://docs.oracle.com/javase/specs/jls/se21/html/jls-8.html#jls-8.4.3.3).
- [Spring Boot Reference — `spring.aop.proxy-target-class`](https://docs.spring.io/spring-boot/appendix/application-properties/index.html) (Core properties).
- Mã nguồn `AbstractAutowireCapableBeanFactory#doCreateBean`, `initializeBean` và `AbstractAutoProxyCreator#postProcessAfterInitialization` trong spring-framework — đọc trực tiếp thứ tự ở §3.1.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
