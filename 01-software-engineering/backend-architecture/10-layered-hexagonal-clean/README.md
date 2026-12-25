---
id: ARCH-10
title: "Layered, Hexagonal, Clean Architecture"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-09]
related_lessons: []
related_existing: []
last_updated: 2026-12-24
---

# ARCH-10 · Layered, Hexagonal, Clean Architecture

> **TL;DR** — Kiến trúc code là quyết định *cái gì được phép biết về cái gì*.
> - **Layered:** controller → service → repository. Dễ hiểu, đủ cho phần lớn CRUD. Nhược điểm: nghiệp vụ phụ thuộc xuống database.
> - **Hexagonal (ports & adapters):** nghiệp vụ ở giữa định nghĩa interface nó cần; web, DB, Kafka là phần cắm vào. Mũi tên phụ thuộc luôn hướng *vào trong*.
> - **Clean Architecture** là cùng ý tưởng, chia thêm vòng.
> - Lợi ích chính: test nghiệp vụ trong mili giây, không cần DB; thay hạ tầng không động vào nghiệp vụ.
> - Cái giá: thêm interface, thêm mapping. Nếu "nghiệp vụ" chỉ là lưu và đọc thì đó là chi phí không có lợi ích.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |
| **Tiên quyết** | [ARCH-09](../09-circuit-breaker-bulkhead/README.md) |

**Phạm vi bắt buộc**
- layered và nhược điểm
- ports & adapters
- dependency rule
- domain model vs anemic model
- khi nào kiến trúc này là quá mức

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Hexagonal giúp test dễ hơn ra sao? → §3.4
- Khi nào layered là đủ? → §3.6

**Ý tưởng lab / demo**
- Cùng 1 use case viết theo layered và hexagonal, so sánh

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

## 🗓️ Lộ trình học bài này (2–3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1, E2 | nhìn một file import là nói được nó vi phạm gì |
| 2 (60') | §3.4–§4 | E3, E4, đọc hai bản code ở [lab/](./lab/README.md) | vẽ được port nào ai định nghĩa, ai cài đặt |
| 3 (cuối tuần) | §5–§8 | E5–E8 | bảo vệ được cả hai phía: "cần hexagonal" và "layered là đủ" |

**Hướng tiếp cận:** đừng bắt đầu từ sơ đồ hình lục giác. Bắt đầu từ một câu hỏi: *để kiểm tra quy tắc giảm giá này, tôi có phải khởi động database không?* Nếu có, quy tắc đang dính vào hạ tầng, và mọi thứ trong bài là cách gỡ nó ra.

## 1. Vấn đề: tại sao phải biết cái này?

`OrderService.placeOrder()` dài 300 dòng: kiểm tra giỏ, tính giảm giá, trừ kho bằng SQL, gọi cổng thanh toán, gửi email, ghi audit. Yêu cầu mới: "đơn trên 2 triệu của khách VIP được giảm thêm 5%".

- Quy tắc giảm giá là 6 dòng `if`, nhưng muốn test phải có DB, có cổng thanh toán giả, có SMTP. Test mất 20 giây và hay lỗi vặt.
- Đổi cổng thanh toán: phải sửa chính file chứa quy tắc giảm giá, và có thể làm hỏng nó.
- Cùng quy tắc cần dùng trong job nhập đơn hàng loạt, nhưng method nhận `HttpServletRequest`.

Không câu lệnh nào sai cả. Cái sai là *phụ thuộc*: thứ hay đổi (công nghệ) và thứ quý giá (nghiệp vụ) dính vào nhau.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: ổ cắm điện.** Máy pha cà phê không biết điện đến từ thủy điện hay pin. Nó chỉ quy định hình dạng phích cắm. *Port* là hình dạng phích cắm, do **máy** quy định. *Adapter* là thứ biến nguồn điện cụ thể thành đúng hình dạng đó.

```mermaid
flowchart LR
    subgraph Driving["Phía gọi vào (driving)"]
      W[REST controller]
      J[Batch job]
      T[Test]
    end
    subgraph Core["Lõi nghiệp vụ"]
      IP(["port vào:<br/>PlaceOrder"])
      D["Domain<br/>Order, Discount"]
      OP1(["port ra:<br/>Orders"])
      OP2(["port ra:<br/>PaymentGateway"])
      IP --> D
      D --> OP1
      D --> OP2
    end
    subgraph Driven["Phía được gọi (driven)"]
      P[PostgresOrders]
      V[VnpayGateway]
    end
    W --> IP
    J --> IP
    T --> IP
    P -. cài đặt .-> OP1
    V -. cài đặt .-> OP2
```

**Chỗ ẩn dụ không còn đúng:** nguồn điện nào cũng cho 220V như nhau. PostgreSQL và MongoDB thì không: chúng khác nhau về transaction, về ràng buộc, về cách lỗi. Port che được *cú pháp*, không che hết được *ngữ nghĩa*. "Đổi DB chỉ cần thay adapter" thường là lời hứa quá mức.

## 3. Cơ chế bên trong

### 3.1 Layered và nhược điểm

```text
Controller → Service → Repository → Database
```
Quy tắc: tầng trên gọi tầng dưới, không gọi ngược. Đơn giản, ai cũng hiểu.

Nhược điểm nằm ở chiều mũi tên: **Service phụ thuộc Repository**, tức nghiệp vụ phụ thuộc lưu trữ. Hệ quả thường gặp:
- Entity JPA trở thành model của mọi tầng; đổi cột là đổi API.
- Thiết kế bắt đầu từ bảng, không từ hành vi.
- Service chỉ có một nơi chứa mọi thứ, nên nó phình ra.
- Không có gì ngăn controller gọi thẳng repository, và rồi có người làm thế.

Đó là khuynh hướng, không phải định mệnh. Layered *có kỷ luật* (repository là interface, entity không lọt ra API) đã rất gần hexagonal.

### 3.2 Dependency rule: đảo mũi tên bằng cách nào?

Lúc chạy, nghiệp vụ *vẫn gọi* tới DB. Điều đổi là phụ thuộc trong *source code*. Kỹ thuật là Dependency Inversion ([CQ-01](../../code-quality/01-solid-in-practice/README.md)):

```java
// package order.domain: KHÔNG import Spring, JDBC, HTTP
public interface Orders {                       // port ra: lõi nói nó CẦN gì, bằng ngôn ngữ nghiệp vụ
    void save(Order order);
    Optional<Order> byId(OrderId id);
}

// package order.adapter.postgres: import domain, không ngược lại
class PostgresOrders implements Orders { … }
```

Mấu chốt là **ai sở hữu interface**. Interface nằm trong package của lõi, được đặt tên theo nhu cầu của lõi. Nếu interface tên `OrderJpaRepository extends JpaRepository<OrderEntity, Long>` thì mũi tên chưa hề đảo: lõi vẫn biết JPA.

Cách kiểm tra máy móc: mở các file trong `domain`, đọc dòng `import`. Thấy `jakarta.persistence`, `org.springframework`, `java.sql`, `com.fasterxml` là rò rỉ.

### 3.3 Domain model và anemic model

**Anemic:** object chỉ có getter/setter, mọi quy tắc nằm ở service.
```java
if (order.getStatus() == PAID) { order.setStatus(CANCELLED); order.setRefundAmount(order.getTotal()); }
```
Quy tắc "hủy đơn đã trả tiền phải hoàn tiền" nằm ở người gọi. Năm nơi gọi thì năm bản sao, và nơi thứ sáu quên.

**Rich:** object tự bảo vệ quy tắc của nó.
```java
public Refund cancel() {
    if (status == SHIPPED) throw new OrderAlreadyShipped(id);
    status = CANCELLED;
    return new Refund(id, paidAmount);
}
```
Không thể tạo ra trạng thái sai từ bên ngoài, vì không có `setStatus`. Đánh đổi: ORM thường muốn setter và constructor rỗng, nên hoặc tách entity khỏi domain (thêm mapping), hoặc chấp nhận vài thỏa hiệp.

Anemic không phải lúc nào cũng xấu. Nếu không *có* quy tắc nào thì object rỗng là phản ánh đúng thực tế.

### 3.4 Hexagonal giúp test dễ hơn ra sao?

| Muốn kiểm tra | Layered, service dính JPA | Hexagonal |
| :--- | :--- | :--- |
| Quy tắc giảm giá | mock repository, hoặc dựng DB | `new Order(...)`, gọi method, assert |
| Cả use case | `@SpringBootTest` + Testcontainers, vài giây trở lên | use case thật + adapter in-memory, mili giây |
| Câu SQL đúng | cùng test ở trên | test riêng cho adapter, với PostgreSQL thật |
| Cổng thanh toán timeout | khó tạo | adapter giả ném `PaymentUnavailable` |

Điểm hay bị bỏ qua: **adapter giả in-memory khác mock**. Mock kiểm tra "có gọi `save` với tham số X không", nên refactor là vỡ. Adapter in-memory là một cài đặt thật dùng `HashMap`; test nói về *kết quả*: "đặt đơn xong thì tìm lại được" ([CQ-07](../../code-quality/07-test-pyramid-mocking/README.md)).

Rủi ro đi kèm: bản giả cư xử khác bản thật (không có unique constraint). Cách trị là **contract test**: một bộ test viết theo interface `Orders`, chạy cho *cả* bản in-memory lẫn bản PostgreSQL.

### 3.5 Transaction đặt ở đâu?

Câu hỏi khó nhất trong thực tế. Lõi không nên biết Spring, nhưng "lưu đơn và trừ kho cùng thành công hoặc cùng thất bại" là yêu cầu *nghiệp vụ*. Ba lựa chọn:
1. `@Transactional` trên lớp use case (tầng application). Thực dụng, rò một annotation. Đa số đội chọn cách này.
2. Bọc use case bằng decorator có transaction ở phần cấu hình. Lõi sạch, khó thấy hơn.
3. Port `UnitOfWork`. Sạch và tường minh, dài dòng.

Chọn 1 trừ khi có lý do. Kiến trúc là công cụ, không phải tôn giáo. Hai điều không thỏa hiệp: gọi HTTP không nằm trong transaction ([ARCH-03](../03-transactional-pitfalls/README.md)), và domain model không biết transaction tồn tại.

### 3.6 Khi nào layered là đủ, khi nào hexagonal là quá mức?

| Dấu hiệu | Nghiêng về |
| :--- | :--- |
| Phần lớn API là lưu/đọc/sửa một bảng | layered |
| Prototype, công cụ nội bộ, đời sống dưới một năm | layered |
| Đội nhỏ, một cổng vào, một DB, không đổi | layered |
| Quy tắc nhiều, đổi thường, sai là mất tiền | hexagonal |
| Nhiều cổng vào cho cùng nghiệp vụ (REST, batch, message) | hexagonal |
| Phụ thuộc nhiều hệ ngoài khó test | hexagonal cho *phần đó* |
| Hệ legacy cần thay dần hạ tầng | port ở đúng đường ranh cần thay |

Bạn không phải chọn một lần cho cả hệ thống. Module tính giá dùng hexagonal, module quản lý danh mục dùng layered, cùng một codebase, hoàn toàn hợp lý.

**Dấu hiệu quá mức:** mỗi trường mới phải sửa 7 file; interface nào cũng chỉ có một cài đặt và không test nào dùng bản giả; ba class `OrderDto`, `Order`, `OrderEntity` có trường y hệt nhau; use case chỉ gọi thẳng repository.

### 3.7 Clean, Onion, Hexagonal khác gì nhau?

Cùng một quy tắc phụ thuộc hướng vào trong. Hexagonal (Cockburn, 2005) chỉ nói trong/ngoài và ports. Onion và Clean chia phần trong thành vòng: entities → use cases → interface adapters → frameworks. Đừng tranh cãi tên gọi; hãy kiểm tra chiều `import`.

## 4. Code minh họa

### 4.1 Layered dính chặt
```java
@Service
class OrderService {
    @Transactional
    public Long place(OrderRequest req) {
        CustomerEntity c = customerRepo.findById(req.customerId()).orElseThrow();
        long total = req.lines().stream().mapToLong(l -> l.price() * l.qty()).sum();
        if (c.getTier().equals("VIP") && total > 2_000_000) total = total * 95 / 100; // quy tắc lẫn giữa hạ tầng
        OrderEntity e = new OrderEntity(); e.setTotal(total); e.setStatus("NEW");
        orderRepo.save(e);
        vnpay.charge(e.getId(), total);          // ❌ HTTP trong transaction
        return e.getId();
    }
}
```

### 4.2 Hexagonal
```java
// domain: Java thuần
public record DiscountPolicy(Money threshold, int vipPercent) {
    public Money apply(CustomerTier tier, Money total) {
        boolean eligible = tier == CustomerTier.VIP && total.isGreaterThan(threshold);
        return eligible ? total.minusPercent(vipPercent) : total;
    }
}

// application: điều phối, không chứa quy tắc
public class PlaceOrder {
    private final Customers customers;      // port ra
    private final Orders orders;            // port ra
    private final DiscountPolicy discount;

    public OrderId handle(PlaceOrderCommand command) {
        Customer customer = customers.byId(command.customerId())
                .orElseThrow(() -> new CustomerNotFound(command.customerId()));
        Money payable = discount.apply(customer.tier(), command.total());
        Order order = Order.awaitingPayment(customer.id(), command.lines(), payable);
        orders.save(order);
        return order.id();                  // thanh toán chạy sau commit, theo sự kiện
    }
}
```

| Thay đổi | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `DiscountPolicy` tách riêng | người làm kinh doanh đọc được, đổi ngưỡng không sợ hỏng chỗ khác | test không cần gì ngoài JDK |
| `PlaceOrderCommand` thay cho request HTTP | batch nhập đơn dùng cùng quy tắc với web | use case không biết ai gọi nó |
| thanh toán tách ra | cổng thanh toán chậm không giữ đơn | không giữ connection DB khi chờ mạng |

### 4.3 Cấu trúc package và kiểm tra tự động
```text
order/
├── domain/        Order, DiscountPolicy, Orders (port), CustomerNotFound
├── application/   PlaceOrder, PlaceOrderCommand
└── adapter/
    ├── web/       OrderController, OrderRequest
    └── postgres/  PostgresOrders
```
```java
@ArchTest
static final ArchRule domainIsPure = noClasses().that().resideInAPackage("..domain..")
        .should().dependOnClassesThat().resideInAnyPackage("..adapter..", "org.springframework..", "jakarta.persistence..", "java.sql..");
```
Quy tắc không có máy kiểm tra sẽ mục dần trong vài tháng.

### 4.4 Legacy corner (Java 7 / JBoss)
- Không cần framework: tách một class Java thuần chứa quy tắc, EJB chỉ còn mở transaction, đọc dữ liệu, gọi class đó, ghi kết quả. Đã được 80% lợi ích.
- Interface port + DAO JDBC cũ làm adapter: cách này cũng là bước đầu của Strangler ([CQ-05](../../code-quality/05-seams-strangler/README.md)).
- Domain không nhận `ResultSet` hay `HttpSession`. Chỉ riêng quy tắc này đã cho phép viết test đầu tiên.

## 5. Quan sát & đo đạc
- **Thời gian chạy test nghiệp vụ:** tính bằng giây trở lên là dấu hiệu dính hạ tầng.
- **Bán kính thay đổi:** `git log --stat` cho 10 thay đổi gần nhất, một yêu cầu nghiệp vụ chạm bao nhiêu package?
- **Đồ thị phụ thuộc:** `jdeps -verbose:package target/classes`, tìm mũi tên từ `domain` ra ngoài và vòng tròn.

## 6. Trade-offs & khi nào KHÔNG dùng
| | Layered | Hexagonal |
| :--- | :--- | :--- |
| Số file cho một CRUD | ít | gấp 2–3 lần |
| Người mới vào hiểu | trong ngày đầu | cần giải thích |
| Test nghiệp vụ | cần mock hoặc DB | Java thuần |
| Thay hạ tầng | sửa trong service | sửa adapter |
| Nguy cơ chính | service phình, dính DB | nghi lễ rỗng |

## 7. Cạm bẫy production
1. **Port lộ công nghệ** — `findAll(Pageable, Specification)` trong domain → đặt tên theo nhu cầu: `overdueOrders(asOf)`.
2. **Trừu tượng che mất chi phí** — port `byId` gọi trong vòng lặp thành N+1 → thêm method theo lô trên port; hiệu năng là một phần của hợp đồng.
3. **Bản giả dễ dãi hơn bản thật** — test xanh, production lỗi unique constraint → contract test.
4. **Làm hexagonal cho toàn bộ hệ cũ cùng lúc** — dự án viết lại không bao giờ xong → làm theo từng use case hay đổi.
5. **Domain exception trở thành HTTP status ở lõi** — lõi ném `ResponseStatusException` → map ở adapter web ([ARCH-05](../05-error-model-versioning/README.md)).

## 8. Liên hệ thực tế công việc
- Chọn method dài nhất chứa quy tắc nghiệp vụ. Tô ba màu: quy tắc, hạ tầng, điều phối. Tách riêng phần tô màu quy tắc thành một class có test. Một buổi chiều là đủ.

## 9. Self-check — Explain-back
1. "Đảo phụ thuộc" đảo cái gì, và cái gì vẫn giữ nguyên lúc chạy?
2. Vì sao interface phải nằm trong package của lõi?
3. Adapter in-memory khác mock ở đâu? Rủi ro của nó và cách trị?
4. Cho một module nên dùng layered, một module nên dùng hexagonal trong hệ thống bạn đang làm.
5. Đặt `@Transactional` ở đâu? Bảo vệ lựa chọn của bạn.

## 10. Cheatsheet 1 trang
- Phụ thuộc hướng vào trong; lõi sở hữu interface.
- Kiểm tra bằng dòng `import` và ArchUnit.
- Quy tắc trong domain, điều phối trong application, công nghệ trong adapter.
- Test: domain bằng Java thuần, use case bằng adapter giả, adapter bằng hạ tầng thật.
- Không có quy tắc nghiệp vụ → layered.

## 11. Tài liệu tham khảo
- Alistair Cockburn — [Hexagonal Architecture](https://alistair.cockburn.us/hexagonal-architecture/) (2005).
- Robert C. Martin — [The Clean Architecture](https://blog.cleancoder.com/uncle-bob/2012/08/13/the-clean-architecture.html).
- Martin Fowler — [AnemicDomainModel](https://martinfowler.com/bliki/AnemicDomainModel.html), [PresentationDomainDataLayering](https://martinfowler.com/bliki/PresentationDomainDataLayering.html).
- [ArchUnit User Guide](https://www.archunit.org/userguide/html/000_Index.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
