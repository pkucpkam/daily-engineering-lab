---
id: ARCH-13
title: "DDD vừa đủ: bounded context, aggregate, ranh giới transaction"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-11]
related_lessons: [ARCH-10, ARCH-11, ARCH-12, CQ-02, DIST-11, DIST-12]
related_existing: []
last_updated: 2026-12-28
---

# ARCH-13 · DDD vừa đủ: bounded context, aggregate, ranh giới transaction

> **TL;DR** — DDD trả lời hai câu: *chia hệ thống ở đâu* (chiến lược) và *đặt luật nghiệp vụ ở đâu* (chiến thuật).
> - **Bounded context:** vùng mà một từ có đúng một nghĩa. Đây là phần giá trị nhất, dùng được cả khi bạn không áp dụng phần còn lại.
> - **Aggregate:** nhóm object luôn phải đúng *cùng nhau*. Một aggregate = một ranh giới nhất quán = một transaction = một khóa.
> - Aggregate to thì mọi người giẫm chân nhau. Lab: 20 người mua 20 mã khác nhau, cả kho là một aggregate thì **1/20** thành công; mỗi mã một aggregate thì **20/20**.
> - Aggregate trỏ tới nhau bằng **id**, phối hợp bằng **domain event**.
> - CRUD đơn giản không cần những thứ này.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |
| **Tiên quyết** | [ARCH-11](../11-modular-monolith-vs-microservices/README.md) |

**Phạm vi bắt buộc**
- ubiquitous language, bounded context, context map
- entity và value object
- aggregate, bất biến, ranh giới transaction
- domain event và nối với outbox
- anemic vs rich model
- khi nào không cần DDD

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Aggregate nên to hay nhỏ? → §3.4
- Một luật trải trên nhiều aggregate thì đặt ở đâu? → §3.5
- Vì sao `Order` không nên giữ tham chiếu `Customer`? → §3.4

**Ý tưởng lab / demo**
- Cùng một bài toán giữ hàng, aggregate to và aggregate nhỏ, đếm số lần xung đột

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1, E2 | nghe một câu nghiệp vụ và chỉ ra từ nào đang mang hai nghĩa |
| 2 (75') | §3.3–§3.6 | E3, E4; chạy [lab/](./lab/README.md) | với một luật bất kỳ, nói được aggregate nào giữ nó |
| 3 (cuối tuần) | §4–§8 | E5–E8 | vẽ được aggregate cho Project 1 và bảo vệ từng ranh giới |

**Hướng tiếp cận:** bắt đầu từ **luật**, không từ danh từ hay bảng. Viết ra mọi câu dạng "không bao giờ được…", "luôn phải…". Mỗi câu hỏi tiếp: *phải đúng ngay lập tức, hay đúng sau vài giây cũng được?* Câu trả lời quyết định ranh giới.

## 1. Vấn đề: tại sao phải biết cái này?

`OrderService` dài 3.000 dòng, `Order` chỉ có getter và setter. Luật "đơn đã đặt thì không được sửa" nằm ở `updateOrder`. Sáu tháng sau có người viết job nhập đơn từ file, gọi `order.setStatus(...)` và `order.getLines().add(...)` trực tiếp. Tổng tiền không khớp các dòng hàng. Kế toán phát hiện sau hai tháng.

Chuyện ngược lại cũng xảy ra: một đội đọc sách DDD, dựng `Customer` chứa mọi `Order`, mọi `Payment`. Mỗi lần thêm đơn phải nạp cả lịch sử của khách, và hai nhân viên cùng phục vụ một khách thì luôn có một người nhận lỗi version.

Cả hai đều do trả lời sai câu hỏi: *những gì phải đúng cùng nhau?*

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** aggregate là một **quầy giao dịch** có một nhân viên. Mọi thay đổi với hồ sơ của quầy đều qua người đó, từng người một, và người đó không bao giờ để hồ sơ sai. Hai quầy khác nhau làm việc song song, nhắn nhau bằng giấy.

```mermaid
flowchart LR
    subgraph Sales["Context: Bán hàng"]
        O["Order (root)"] --> L1[OrderLine]
        O --> L2[OrderLine]
    end
    subgraph Inv["Context: Kho"]
        S1["StockItem A"]
        S2["StockItem B"]
    end
    O -. "OrderPlaced (event, chỉ mang id và số lượng)" .-> S1
    O -. "OrderPlaced" .-> S2
```

**Chỗ ẩn dụ không còn đúng:** nhân viên thật tự nhớ. Aggregate mỗi lần làm việc đều được nạp mới từ DB, nên "từng người một" phải do **khóa** bảo đảm (thường là cột version), không phải do object.

## 3. Cơ chế bên trong

### 3.1 Ngôn ngữ chung và bounded context

**Ubiquitous language:** code dùng đúng từ của người làm nghiệp vụ. Họ nói "giữ hàng", code là `reserve()`, không phải `updateStockStatus(2)`. Lợi ích đo được: đọc code cho người nghiệp vụ nghe, họ sửa được bạn.

**Bounded context:** phạm vi trong đó một từ có đúng một nghĩa. "Khách hàng" với bán hàng là người đang mua; với kế toán là mã số thuế và công nợ; với hỗ trợ là lịch sử khiếu nại. Ép thành một class `Customer` 80 trường thì ba đội cùng sửa một file.

Cách tìm ranh giới:
1. **Từ đổi nghĩa**, hoặc hai bộ phận cãi nhau về định nghĩa.
2. **Người chịu trách nhiệm khác nhau.**
3. **Nhịp đổi khác nhau** (khuyến mãi đổi hằng tuần, sổ cái đổi hằng năm).
4. Kiểm tra bằng git: file nào hay đổi cùng nhau?

[ARCH-11](../11-modular-monolith-vs-microservices/README.md) biến ranh giới này thành module.

### 3.2 Các context nói chuyện với nhau: context map

| Quan hệ | Nghĩa | Ví dụ |
| :--- | :--- | :--- |
| Customer–Supplier | bên dưới đặt yêu cầu, bên trên có kế hoạch đáp ứng | Bán hàng cần API tồn kho |
| Conformist | bên dưới chấp nhận nguyên model bên trên | tích hợp API của ngân hàng |
| **Anti-Corruption Layer** | lớp dịch ở biên, giữ model của mình sạch | bọc hệ legacy có trường `TRANG_THAI='07'` |
| Published Language | định dạng chung có tài liệu, có phiên bản | event Kafka có schema ([DIST-15](../../distributed-systems/15-data-contracts-schema-evolution/README.md)) |
| Shared Kernel | hai đội dùng chung một phần code | chỉ nên rất nhỏ, ví dụ `Money` |

Với hệ legacy, ACL là thứ đáng làm đầu tiên: mọi chỗ hiểu mã `'07'` nằm trong một class duy nhất. Nó cũng là cái vỏ để tách dần ([CQ-05](../../code-quality/05-seams-strangler/README.md)).

### 3.3 Entity và value object

| | Entity | Value object |
| :--- | :--- | :--- |
| Định danh | có id, theo dõi qua thời gian | không; bằng nhau khi giá trị bằng nhau |
| Thay đổi | có | không, tạo cái mới |
| Ví dụ | `Order`, `StockItem` | `Money`, `Sku`, `Address`, `DateRange` |
| Trong Java 21 | class | `record` với kiểm tra trong constructor |

Value object là phần **rẻ nhất và lời nhất**. `Money` không cho cộng VND với USD. `transfer(OrderId, Sku)` không thể truyền ngược tham số như `transfer(String, String)`. Một khi đã có object thì nó hợp lệ, nơi dùng không cần kiểm tra lại.

### 3.4 Aggregate: to hay nhỏ?

Aggregate là nhóm entity và value object có một **root**. Bốn luật:

1. **Bên ngoài chỉ giữ tham chiếu tới root.** Sửa dòng hàng phải qua `order.addLine(...)`, không có `order.getLines().add(...)`.
2. **Bất biến bên trong đúng sau mỗi method.** `Order.total()` tính từ các dòng nên không thể lệch.
3. **Một transaction sửa một aggregate.** Cần sửa cái thứ hai: dùng event.
4. **Trỏ tới aggregate khác bằng id.**

Vì sao luật 4? `Order` giữ `Customer` thì: (a) nạp đơn kéo theo khách, rồi đơn của khách ([ARCH-12](../12-jpa-hibernate-internals/README.md)); (b) ai cũng viết được `order.getCustomer().setAddress(...)`, tức sửa hai aggregate trong một transaction mà không ai để ý; (c) sau này không tách service được.

**Kích thước:** nhỏ nhất mà vẫn giữ được bất biến. Aggregate là đơn vị khóa, nên to là tranh chấp:

| Thiết kế (lab: 20 người, 20 mã khác nhau, cùng lúc) | Thành công lần đầu |
| :--- | ---: |
| Cả kho là một aggregate, một version | **1/20** |
| Mỗi mã hàng một aggregate | **20/20** |

19 người thua dù không ai đụng vào mã của ai. Đây là **xung đột giả**.

Quá nhỏ cũng sai: tách `OrderLine` thành aggregate riêng thì không ai giữ được luật "tổng đơn không vượt hạn mức". Hai người cùng thêm dòng, mỗi người thấy tổng còn dưới hạn mức, cộng lại thì vượt. Đó chính là write skew ([DB-11](../../database/11-write-skew-serializable/README.md)).

**Câu hỏi quyết định:** *nếu hai người sửa A và B cùng lúc, có luật nào bị vỡ không?* Có thì chung aggregate. Không thì tách.

### 3.5 Luật trải trên nhiều aggregate

"Tổng nợ của khách không vượt 100 triệu" liên quan mọi đơn của khách. Ba lựa chọn:

1. **Tìm aggregate còn thiếu.** Tạo `CreditAccount` giữ số đã dùng; đặt đơn phải `hold(orderId, amount)`. Luật trở về trong một aggregate. Thường là câu trả lời đúng nhất, và người nghiệp vụ thường đã có sẵn tên cho nó.
2. **Nhất quán sau (eventual).** Đặt đơn trước, kiểm tra sau, vượt thì hủy hoặc chờ duyệt. Hỏi nghiệp vụ: *hiện nay khi việc này xảy ra thì anh chị làm gì?* Họ thường đã có quy trình.
3. **Sửa hai aggregate trong một transaction.** Vẫn làm được trong monolith. Chấp nhận khi hiếm tranh chấp, và ghi vào ADR: bạn vừa buộc hai module dính vào nhau.

Luật "một transaction một aggregate" là mặc định tốt, không phải định luật.

### 3.6 Domain event

Event là việc **đã xảy ra**: `OrderPlaced`, không phải `PlaceOrder` (đó là lệnh). Aggregate ghi event vào danh sách của mình; application service lấy ra sau khi gọi method:

```java
@Transactional
void place(OrderId id) {
    Order order = orders.get(id);
    order.place();                       // luật nằm ở đây
    orders.save(order);
    outbox.append(order.pullEvents());   // cùng transaction với đơn
}
```

Ghi event vào bảng outbox *cùng transaction* để không mất event khi app chết giữa chừng ([DIST-11](../../distributed-systems/11-outbox-pattern/README.md)). Bên nhận phải chịu được event trùng. Spring Data có `AbstractAggregateRoot` làm phần gom event.

**Domain event khác integration event.** Event nội bộ đổi tự do. Event ra khỏi context là hợp đồng: tối giản, có phiên bản, không để lộ cấu trúc bên trong.

### 3.7 Ba loại service

| Loại | Việc | Không được |
| :--- | :--- | :--- |
| Application service | mở transaction, nạp aggregate, gọi *một* method, lưu, phát event | chứa `if` nghiệp vụ |
| Domain service | luật không thuộc riêng aggregate nào (tính phí từ biểu phí và đơn) | biết HTTP, DB |
| Repository | nạp và lưu **cả aggregate** | có repository cho `OrderLine` |

Màn hình danh sách và báo cáo không đi qua aggregate: đọc thẳng bằng projection.

## 4. Code minh họa

```java
// SAI: túi dữ liệu. Ai gọi cũng được, sai lúc nào cũng được
order.setStatus("PLACED");
order.getLineAmounts().add(500_000L);   // tổng không đổi theo

// ĐÚNG: trạng thái sai không biểu diễn được
public void place() {
    requireDraft();
    if (lines.isEmpty()) throw new IllegalStateException("đơn rỗng");
    status = Status.PLACED;
    events.add(new OrderPlaced(id, quantities(), total()));
}
```

Test cho aggregate là unit test thuần, không Spring, không DB, chạy trong mili giây. Nếu test luật nghiệp vụ mà phải dựng context, luật đang nằm sai chỗ.

### 4.1 Với JPA

Cách thực dụng: dùng luôn entity JPA làm aggregate. Bỏ setter công khai, trả `List.copyOf(lines)`, `cascade = ALL` và `orphanRemoval` chỉ từ root xuống con, tham chiếu ngoài là cột `customerId` thường, `@Version` ở root.

Lưu ý: thêm một `OrderLine` không phải lúc nào cũng tăng version của root (với `mappedBy`, phía sở hữu quan hệ là dòng hàng). Nếu bất biến phụ thuộc các dòng, nạp root bằng `LockModeType.OPTIMISTIC_FORCE_INCREMENT`, hoặc cập nhật một cột `total` ở root.

Tách hẳn domain model khỏi entity JPA chỉ đáng khi model và bảng khác nhau nhiều, vì giá là một lớp ánh xạ phải nuôi.

### 4.2 Legacy corner (Java 7 / JDBC)

Không cần framework. Làm theo thứ tự lời nhất trước: (1) value object cho tiền và mã; (2) một class dịch mã trạng thái (ACL); (3) gom các `if` về trạng thái từ nhiều DAO vào một class `Order`; (4) thêm cột `version` và điều kiện trong `UPDATE`. Java 7 không có record: class `final`, field `final`, tự viết `equals`/`hashCode`.

## 5. Quan sát & đo đạc

- **Aggregate quá to:** đếm lỗi optimistic lock theo loại aggregate; số dòng nạp cho mỗi lệnh ghi.
- **Ranh giới sai:** `git log --name-only` rồi đếm cặp package hay đổi cùng nhau trong 6 tháng.
- **Model nghèo:** `grep -rn "setStatus(" src/main` ra bao nhiêu file? Mỗi file là một nơi có thể phá luật.
- **Transaction sửa nhiều aggregate:** bật log SQL, tìm transaction UPDATE từ hai bảng root trở lên.

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Transaction script | nhanh, ai đọc cũng hiểu | luật lặp lại khi nghiệp vụ phình | CRUD, admin, ít luật |
| Rich model + aggregate | luật một chỗ, test nhanh | cần hiểu nghiệp vụ, nhiều class hơn | phần lõi có nhiều luật và trạng thái |
| Aggregate + event sourcing | có lịch sử đầy đủ | phức tạp hơn hẳn ([DIST-13](../../distributed-systems/13-cqrs-event-sourcing/README.md)) | lịch sử *là* nghiệp vụ |

Áp dụng **theo từng context**. Phần lõi tạo khác biệt cho công ty thì đầu tư. Phần phụ trợ (danh mục, cấu hình) để CRUD. Phần ai cũng giống (gửi email, đăng nhập) thì mua hoặc dùng sẵn.

## 7. Cạm bẫy production

1. **Aggregate theo sơ đồ bảng** — nạp cả cây, lỗi version liên tục → gom theo khóa ngoại thay vì theo bất biến → liệt kê luật trước, vẽ sau.
2. **Gửi event trước khi commit** — bên kia xử lý đơn không tồn tại → rollback sau khi đã gửi → outbox.
3. **Event chở cả entity** — đổi một cột nội bộ làm vỡ consumer → rò model ra ngoài → event riêng, chỉ những gì cần.
4. **DDD hình thức** — có đủ thư mục `domain`, `application`, `infrastructure` nhưng entity vẫn toàn setter → áp mẫu thư mục, bỏ qua luật → kiểm tra bằng câu hỏi "luật X nằm ở đâu?".
5. **`Money` bằng `double`** — lệch vài đồng → số nhị phân không biểu diễn đúng 0,1 → `long` đơn vị nhỏ nhất hoặc `BigDecimal`.

## 8. Liên hệ thực tế công việc

Tuần này: chọn một cột trạng thái trong hệ bạn đang làm. Tìm mọi nơi ghi cột đó, vẽ sơ đồ chuyển trạng thái *thật* từ code rồi đưa cho người nghiệp vụ xem. Gần như chắc chắn có ít nhất một mũi tên khiến họ ngạc nhiên.

## 9. Self-check — Explain-back

1. Bounded context khác module và khác microservice ở đâu?
2. Vì sao nói aggregate là đơn vị nhất quán, đơn vị transaction và đơn vị khóa?
3. Aggregate quá to gây gì? Quá nhỏ gây gì? Ví dụ cho mỗi bên.
4. Một luật liên quan nhiều aggregate: kể ba cách và khi nào dùng.
5. Khi nào không nên dùng DDD chiến thuật?

## 10. Cheatsheet 1 trang

- Từ đổi nghĩa = ranh giới context.
- Luật trước, object sau. "Hai người sửa A và B cùng lúc có vỡ luật không?"
- Aggregate: root duy nhất, nhỏ nhất có thể, trỏ ra ngoài bằng id, một transaction một cái.
- Value object trước tiên: `Money`, `Sku`, `OrderId`.
- Event thì quá khứ, ghi cùng transaction, bên nhận lũy đẳng.
- Đọc danh sách không đi qua aggregate.

## 11. Tài liệu tham khảo

- Eric Evans — *Domain-Driven Design*; bản tóm tắt miễn phí [DDD Reference](https://www.domainlanguage.com/ddd/reference/).
- Vaughn Vernon — [Effective Aggregate Design](https://www.dddcommunity.org/library/vernon_2011/) (ba phần): nguồn của các luật ở §3.4.
- Martin Fowler — [BoundedContext](https://martinfowler.com/bliki/BoundedContext.html), [AnemicDomainModel](https://martinfowler.com/bliki/AnemicDomainModel.html), [DDD_Aggregate](https://martinfowler.com/bliki/DDD_Aggregate.html).
- Vlad Khononov — *Learning Domain-Driven Design*: cách chọn mẫu theo loại subdomain.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
