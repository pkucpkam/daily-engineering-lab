---
id: ARCH-11
title: "Modular monolith vs Microservices"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-10]
related_lessons: []
related_existing: []
last_updated: 2026-12-24
---

# ARCH-11 · Modular monolith vs Microservices

> **TL;DR** — Microservices giải quyết vấn đề *tổ chức* (nhiều đội giẫm chân nhau) bằng cách nhận thêm vấn đề *kỹ thuật* (mạng, dữ liệu phân tán, vận hành).
> - **Modular monolith:** một ứng dụng deploy chung, bên trong chia module có ranh giới *được máy kiểm tra*. Điểm khởi đầu tốt cho đa số hệ thống.
> - **Tách service khi có lý do đo được:** nhịp deploy khác nhau, nhu cầu scale khác hẳn, đội độc lập, yêu cầu cô lập lỗi/bảo mật.
> - **Distributed monolith** là kết cục tệ nhất: nhiều service nhưng phải deploy cùng nhau, chung DB, chết cùng nhau.
> - Ranh giới module sai trong monolith sửa mất vài ngày. Sai giữa các service mất vài quý.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |
| **Tiên quyết** | [ARCH-10](../10-layered-hexagonal-clean/README.md) |

**Phạm vi bắt buộc**
- module boundaries (bounded context)
- Spring Modulith
- chi phí microservices (network, data, ops)
- khi nào tách service
- distributed monolith

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Dấu hiệu nào cho thấy nên tách service? → §3.4
- Distributed monolith là gì? → §3.5

**Ý tưởng lab / demo**
- Modular monolith với Spring Modulith, kiểm tra vi phạm boundary bằng test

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
| 1 (60') | §1–§3.3 | E1, E2 | kể được chi phí của việc thay một lời gọi hàm bằng lời gọi mạng |
| 2 (60') | §3.4–§4 | E3, E4 | nhìn một sơ đồ service và chỉ ra dấu hiệu distributed monolith |
| 3 (cuối tuần) | §5–§8 | [lab/](./lab/README.md), E5–E8 | viết được ADR tách hoặc *không* tách một module |

**Hướng tiếp cận:** đảo câu hỏi. Đừng hỏi "có nên dùng microservices không?". Hỏi "vấn đề nào hiện có mà *chỉ* triển khai độc lập mới giải quyết được, và chúng ta trả nổi giá của nó không?".

## 1. Vấn đề: tại sao phải biết cái này?

Hai công ty, hai cách khổ:

- **Công ty A**, 60 lập trình viên, một monolith 2 triệu dòng. Mỗi tuần một lần deploy, đêm thứ Năm, 4 giờ. Một lỗi ở module báo cáo chặn bản phát hành của cả 8 đội.
- **Công ty B**, 7 lập trình viên, 23 service. Thêm một trường vào đơn hàng phải sửa 5 repo và deploy đúng thứ tự. Bấm "đặt hàng" gây ra 14 lời gọi mạng. Tìm nguyên nhân một lỗi mất cả ngày.

A cần tách. B đã tách quá sớm. Cả hai đều có thể đã tốt hơn nếu có *ranh giới module rõ ràng*, thứ độc lập với chuyện chạy trong một hay nhiều tiến trình.

## 2. Mô hình tư duy (mental model)

Hai trục **độc lập** với nhau: ranh giới tốt hay xấu, và triển khai chung hay riêng.

```mermaid
quadrantChart
    title Ranh giới và triển khai
    x-axis "Triển khai chung" --> "Triển khai riêng"
    y-axis "Ranh giới mờ" --> "Ranh giới rõ"
    quadrant-1 "Microservices đúng nghĩa"
    quadrant-2 "Modular monolith"
    quadrant-3 "Big ball of mud"
    quadrant-4 "Distributed monolith"
```

**Ẩn dụ:** modular monolith là căn nhà có nhiều phòng, có cửa. Microservices là nhiều căn nhà. Nhà riêng thì tự sơn sửa lúc nào cũng được, nhưng muốn mượn muối phải ra đường.

**Chỗ ẩn dụ không còn đúng:** từ phòng này sang nhà khác không chỉ xa hơn. Con đường *có thể biến mất giữa chừng* mà bạn không biết người kia đã nhận được muối chưa ([DIST-01](../../distributed-systems/01-fallacies/README.md)). Đi từ góc dưới trái thẳng sang phải là đến distributed monolith; phải đi *lên* trước.

## 3. Cơ chế bên trong

### 3.1 Ranh giới module: bounded context

Cùng một chữ "Sản phẩm" nhưng mỗi bộ phận hiểu một khác:

| Ngữ cảnh | "Sản phẩm" là |
| :--- | :--- |
| Danh mục | tên, ảnh, mô tả |
| Kho | mã, số lượng, vị trí kệ, kích thước |
| Định giá | giá gốc, chương trình khuyến mãi |
| Giao hàng | cân nặng, hàng dễ vỡ |

Một class `Product` 80 trường phục vụ tất cả là nguồn gốc của dính chặt: mọi đội cùng sửa một file. **Bounded context** nói rằng mỗi ngữ cảnh có model riêng, nối nhau bằng id.

Cách tìm ranh giới: theo *năng lực nghiệp vụ* (đặt hàng, thanh toán, kho), không theo tầng kỹ thuật (service truy cập dữ liệu, service validate). Dấu hiệu ranh giới tốt: đa số yêu cầu mới chỉ chạm một module. Kiểm tra bằng lịch sử git: những file nào hay đổi *cùng nhau*?

Một module tốt có: API công khai nhỏ, phần trong giấu kín, **bảng dữ liệu riêng** mà module khác không đụng vào, sự kiện báo cho bên ngoài biết điều gì đã xảy ra.

### 3.2 Modular monolith giữ ranh giới bằng gì?

Trong một tiến trình, không gì ngăn `import` bừa. Cần người gác:

- **Java package-private:** chỉ `public` những gì thuộc API.
- **Spring Modulith:** mỗi package con trực tiếp của package chính là một module. Kiểu trong package gốc của module là API, kiểu trong package con (`order.internal`) là nội bộ. `ApplicationModules.of(App.class).verify()` làm test đỏ khi có truy cập trái phép hoặc vòng phụ thuộc.
- **Nhiều Maven module:** trình biên dịch gác, chặt nhất, cồng kềnh nhất.
- **Dữ liệu:** mỗi module một schema PostgreSQL. Cấm join chéo.

**Giao tiếp giữa module:** gọi trực tiếp qua API khi cần kết quả ngay; phát sự kiện khi chỉ cần *báo cho biết*. Spring Modulith lưu sự kiện vào bảng (event publication registry) trong cùng transaction, listener lỗi thì có thể phát lại. Đó là outbox trong lòng monolith, và là bước đệm sẵn sàng khi tách service sau này.

### 3.3 Chi phí thật của microservices

| Trong monolith | Khi tách ra |
| :--- | :--- |
| gọi hàm: cỡ nano giây, không thể "mất" | gọi mạng: cỡ mili giây; có thể chậm, mất, trùng → timeout, retry, breaker |
| một transaction ACID | saga, outbox, eventual consistency |
| `JOIN` | gọi API rồi ghép tay, hoặc sao chép dữ liệu |
| đổi tên method: IDE làm trong 1 giây | đổi API: tương thích ngược, versioning, nhiều lần deploy |
| một stack trace | distributed tracing |
| một pipeline, một chỗ xem log | N pipeline, N dashboard, N bộ secret, N lần vá thư viện |
| chạy cả hệ thống trên laptop | cần giả lập, môi trường chung |

**Độ sẵn sàng nhân với nhau.** Request đi qua 10 service nối tiếp, mỗi cái 99,9%: `0,999¹⁰ ≈ 99,0%`. Từ khoảng 43 phút lỗi mỗi tháng thành hơn 7 giờ. **Độ trễ cộng lại, và đuôi tệ hơn:** gọi song song 10 service, mỗi cái có 1% khả năng chậm, thì 9,6% request gặp ít nhất một lần chậm.

### 3.4 Dấu hiệu nào cho thấy nên tách service?

Tách khi có ít nhất một dấu hiệu *đo được*, và module đã có ranh giới rõ:

| Dấu hiệu | Đo thế nào |
| :--- | :--- |
| **Nhịp thay đổi khác nhau** | module khuyến mãi cần deploy 5 lần/ngày, phần còn lại 1 lần/tuần |
| **Đội chờ nhau** | thời gian từ merge đến production, số lần bản phát hành bị đội khác chặn |
| **Hồ sơ tài nguyên khác hẳn** | xử lý ảnh cần 32 GB RAM/GPU, API cần 1 GB |
| **Cần cô lập lỗi** | báo cáo làm OOM kéo theo thanh toán |
| **Yêu cầu bảo mật/tuân thủ** | dữ liệu thẻ cần phạm vi kiểm toán nhỏ (PCI DSS) |

**Không phải lý do:** "code lộn xộn" (tách ra thì lộn xộn *và* phân tán), "để scale" khi nhân bản cả monolith vẫn đủ, "công ty lớn làm vậy", "để dùng công nghệ mới".

Điều kiện cần trước khi tách: CI/CD tự động, giám sát tập trung, tracing, và một đội *sở hữu* service đó cả lúc 3 giờ sáng. Fowler gọi là *microservice prerequisites*.

### 3.5 Distributed monolith là gì?

Hệ thống có *hình dạng* của microservices nhưng *hành vi* của monolith: trả đủ chi phí phân tán mà không được độc lập. Dấu hiệu:

1. Phải deploy nhiều service cùng lúc, hoặc theo thứ tự.
2. Nhiều service đọc/ghi **chung bảng**.
3. Thư viện dùng chung chứa domain model; nâng version là mọi service phải nâng theo.
4. Một request cần chuỗi gọi đồng bộ dài; một service chết thì tất cả chết.
5. Không service nào test được nếu không dựng cả cụm.
6. Mọi tính năng đều cần sửa ≥ 3 repo.

Cách đo dấu hiệu 1 và 6: lấy 30 yêu cầu gần nhất, đếm số repo mỗi yêu cầu chạm vào.

**Đường ra** thường là *gộp lại*. Hai service luôn đổi cùng nhau thực ra là một. Gộp service không phải thất bại; đó là sửa ranh giới.

### 3.6 Lộ trình tách an toàn

```mermaid
flowchart LR
    A["1. Module rõ<br/>trong monolith"] --> B["2. Cắt dữ liệu:<br/>schema riêng, không join chéo"]
    B --> C["3. Đổi lời gọi trực tiếp<br/>thành API/sự kiện"]
    C --> D["4. Chạy tiến trình riêng,<br/>chuyển dần lưu lượng"]
    D --> E["5. Xóa code cũ"]
```
Bước 2 khó nhất và thường bị để cuối. Làm ngược (tách tiến trình trước, dữ liệu sau) là con đường ngắn nhất tới distributed monolith. Sau bước 1–3, hãy *dừng lại và hỏi* có còn cần bước 4 không; nhiều đội thấy đau đã hết.

## 4. Code minh họa

### 4.1 Sai: module chỉ có trên giấy
```java
package com.shop.shipping;
import com.shop.order.internal.OrderEntity;          // ❌ thò tay vào phần trong
@Query("select o from OrderEntity o join ShipmentEntity s on …")   // ❌ join chéo module
```

### 4.2 Đúng: API nhỏ + sự kiện
```java
package com.shop.order;                               // package gốc = API của module
public record OrderPaid(String orderId, String customerId, Instant paidAt) {}

package com.shop.order.internal;                      // nội bộ
@Service class PaymentConfirmation {
    @Transactional void confirm(String orderId) {
        Order order = orders.byId(orderId);
        order.markPaid();
        events.publishEvent(new OrderPaid(order.id(), order.customerId(), clock.instant()));
    }
}

package com.shop.shipping.internal;
@Component class ScheduleShipment {
    @ApplicationModuleListener                        // sau commit, bất đồng bộ, transaction riêng
    void on(OrderPaid event) { shipments.schedule(event.orderId()); }
}
```
```java
class ModularityTest {
    @Test void boundariesAreRespected() { ApplicationModules.of(ShopApplication.class).verify(); }
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Giao hàng nghe sự kiện, không bị gọi | giao hàng lỗi không được làm hỏng việc xác nhận thanh toán | đảo chiều phụ thuộc: `order` không biết `shipping` |
| Sự kiện chỉ mang id và dữ kiện | giao hàng tự hỏi thêm nếu cần | hợp đồng nhỏ, ít phải đổi |
| Test ranh giới trong CI | — | quy ước không có máy gác sẽ mục |

### 4.3 Legacy corner (JBoss)
- Một EAR nhiều WAR/EJB-JAR là monolith nhiều module, có sẵn class loader riêng. Thường ranh giới *code* có, ranh giới *dữ liệu* thì không.
- Bước đầu rẻ nhất: liệt kê bảng → module nào ghi, module nào đọc. Bảng có trên hai module ghi là điểm dính.
- Chạy cùng một EAR trên hai nhóm server (một nhóm cho báo cáo, một cho giao dịch) cho bạn cô lập lỗi mà không cần tách code.

## 5. Quan sát & đo đạc
```bash
# Các cặp file hay đổi cùng nhau: gợi ý ranh giới thật
git log --since=6.months --name-only --pretty=format:'---%h' -- src/main/java
```
Gom theo package và đếm số commit chạm từ hai module trở lên. Trên khoảng 30% là ranh giới chưa đúng (ngưỡng kinh nghiệm, không phải tiêu chuẩn). Theo dõi thêm bốn chỉ số DORA: tần suất deploy, thời gian từ commit tới production, tỉ lệ deploy lỗi, thời gian khôi phục.

## 6. Trade-offs & khi nào KHÔNG dùng
| | Monolith lộn xộn | Modular monolith | Microservices |
| :--- | :--- | :--- | :--- |
| Tốc độ ban đầu | nhanh nhất | nhanh | chậm |
| Tốc độ khi 50+ người | rất chậm | vừa, còn chung lịch deploy | nhanh nếu ranh giới đúng |
| Chi phí vận hành | thấp | thấp | cao |
| Transaction | dễ | dễ trong module | saga |
| Sửa ranh giới sai | khó | **dễ nhất** | rất khó |

Bảng quyết định đầy đủ: [CD-07](../../concept-decisions/monolith-vs-microservices.md).

## 7. Cạm bẫy production
1. **Tách theo danh từ** (`UserService`, `ProductService`) — mọi luồng đều gọi mọi service → tách theo năng lực.
2. **Chung database "tạm thời"** — tạm thời kéo dài nhiều năm; đổi cột làm gãy service lạ → schema và tài khoản DB riêng.
3. **Chuỗi gọi đồng bộ dài** — độ sẵn sàng nhân nhau → sự kiện, sao chép dữ liệu cần đọc.
4. **Sự kiện nội bộ mất khi restart** — `@EventListener` thường chỉ sống trong bộ nhớ → lưu sự kiện cùng transaction.
5. **Thư viện `common` phình** — mọi service phải nâng cùng lúc → chỉ chia sẻ kỹ thuật thuần, chấp nhận lặp vài DTO.

## 8. Liên hệ thực tế công việc
- Vẽ bản đồ bảng → module ghi. Bao nhiêu bảng có hơn một chủ?
- Lấy 10 yêu cầu gần nhất, đếm số module mỗi cái chạm vào.

## 9. Self-check — Explain-back
1. Hai trục "ranh giới" và "triển khai" là gì? Đặt hệ thống bạn đang làm vào đâu?
2. Mất gì khi thay một `JOIN` bằng lời gọi API?
3. Kể ba dấu hiệu đo được cho thấy nên tách, ba lý do nghe hay nhưng sai.
4. Distributed monolith là gì, và vì sao "gộp lại" là câu trả lời hợp lý?
5. Vì sao phải cắt dữ liệu trước khi tách tiến trình?

## 10. Cheatsheet 1 trang
- Ranh giới trước, triển khai sau. Bắt đầu bằng modular monolith.
- Module = API nhỏ + phần trong kín + bảng riêng + sự kiện.
- 10 service nối tiếp × 99,9% ≈ 99%.
- Tách khi: nhịp deploy, đội, tài nguyên, cô lập lỗi, tuân thủ.
- Distributed monolith: deploy chung, DB chung, thư viện domain chung.

## 11. Tài liệu tham khảo
- [Spring Modulith Reference](https://docs.spring.io/spring-modulith/reference/).
- Martin Fowler — [MonolithFirst](https://martinfowler.com/bliki/MonolithFirst.html), [MicroservicePrerequisites](https://martinfowler.com/bliki/MicroservicePrerequisites.html), [BoundedContext](https://martinfowler.com/bliki/BoundedContext.html).
- Sam Newman — *Building Microservices* (2nd ed.), *Monolith to Microservices*.
- Eric Evans — *Domain-Driven Design*, phần Strategic Design.
- [DORA metrics](https://dora.dev/guides/dora-metrics-four-keys/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
