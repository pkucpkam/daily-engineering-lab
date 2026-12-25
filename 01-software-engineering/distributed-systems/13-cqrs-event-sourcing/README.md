---
id: DIST-13
title: "CQRS & Event Sourcing"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-12]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# DIST-13 · CQRS & Event Sourcing

> **TL;DR** — Hai ý tưởng **độc lập**, hay bị gộp làm một:
> - **CQRS:** mô hình để *ghi* khác mô hình để *đọc*. Có thể chỉ là hai lớp trong một DB.
> - **Event sourcing:** lưu *chuỗi sự kiện* làm sự thật; trạng thái hiện tại là kết quả tính lại.
> - CQRS không cần ES. ES gần như buộc phải có CQRS, vì không ai query được một chuỗi sự kiện.
> - Khó nhất của ES không phải lúc viết mà là năm thứ ba: **sự kiện cũ không sửa được**, mà yêu cầu thì đổi.
> - Mặc định: **đừng dùng ES**. Dùng cho phần lõi cần lịch sử tuyệt đối (sổ cái, tranh chấp).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-12](../12-saga-pattern/README.md) |

**Phạm vi bắt buộc**
- tách read/write model
- projection
- event store
- snapshot
- schema evolution của event
- khi nào KHÔNG dùng

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Event sourcing khó ở đâu khi chạy production lâu dài? → §3.6
- CQRS có bắt buộc đi kèm event sourcing không? → §3.2

**Ý tưởng lab / demo**
- Read model projection từ event Kafka cho dashboard đơn hàng

**Tài liệu gốc gợi ý**
- Designing Data-Intensive Applications
- Kafka: The Definitive Guide
- Raft paper (raft.github.io)
- Jepsen analyses
- microservices.io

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
| 1 (60') | §1–§3.3 | E1, E2 | tách được CQRS và ES, cho ví dụ có cái này không có cái kia |
| 2 (75') | §3.4–§4 | E3, E4 | viết được `decide`/`evolve` cho một tài khoản |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | nói được ba lý do *không* dùng ES cho dự án của mình |

**Hướng tiếp cận:** đọc bài này như người *phản biện*. Với mỗi lợi ích, hỏi: "bảng thường + bảng audit có cho tôi 90% điều này không?".

## 1. Vấn đề: tại sao phải biết cái này?

**Vấn đề đọc:** trang tổng quan cần 7 join trên các bảng được chuẩn hóa để *ghi* đúng. Thêm index cho đọc làm ghi chậm.
**Vấn đề lịch sử:** khách hỏi "vì sao số dư của tôi là 1.240.000?". Bảng `account` chỉ biết *hiện tại*. Bảng audit do người nhớ thì ghi, quên thì thôi.

CQRS trả lời câu đầu, ES trả lời câu sau.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** kế toán. Sổ nhật ký chỉ ghi thêm (event store). Bảng cân đối được *tính ra* từ sổ (projection). Ghi sai thì lập bút toán điều chỉnh, không tẩy xóa.

```mermaid
flowchart LR
    U[Lệnh] --> W["Write model<br/>kiểm tra luật"]
    W --> E[("Event store<br/>chỉ ghi thêm")]
    E --> P1["Projection:<br/>số dư hiện tại"]
    E --> P2["Projection:<br/>dashboard theo ngày"]
    E --> P3["Projection:<br/>phát hiện gian lận"]
    Q[Truy vấn] --> P1
```
**Chỗ ẩn dụ không còn đúng:** quy tắc kế toán ổn định hàng trăm năm. Định dạng sự kiện của bạn đổi mỗi quý.

## 3. Cơ chế bên trong

### 3.1 CQRS theo mức
| Mức | Là gì | Nhất quán |
| :---: | :--- | :--- |
| 0 | một model cho tất cả | ngay |
| 1 | tách lớp: lệnh qua domain, truy vấn bằng SQL thẳng ra DTO | ngay |
| 2 | bảng đọc riêng hoặc materialized view, cùng DB | ngay / theo lịch |
| 3 | kho đọc riêng (Elasticsearch, Redis) nuôi bằng sự kiện | trễ |

**Mức 1 giải quyết đa số trường hợp, gần như miễn phí.** Chỉ lên mức 3 khi đo được rằng cần: lúc đó bạn mua luôn bài toán [replication lag](../04-replication-lag/README.md) và outbox.

### 3.2 CQRS có bắt buộc đi với event sourcing không?
Không.
- **CQRS không ES:** bảng thường để ghi, outbox → Elasticsearch để tìm kiếm. Rất phổ biến.
- **ES không CQRS:** về lý thuyết được: chỉ đọc từng aggregate theo id. Ngay khi cần "liệt kê tài khoản có số dư > 1 triệu", bạn phải có projection, tức CQRS.

Còn **event-driven** (service báo nhau bằng sự kiện) là thứ thứ ba, không cần cả hai.

### 3.3 Event sourcing
- **Stream:** chuỗi sự kiện của một aggregate (`account-42`), mỗi sự kiện có `version` tăng dần.
- **decide(state, command) → events:** kiểm tra luật.
- **evolve(state, event) → state:** áp dụng, *không được* kiểm tra hay từ chối: chuyện đã xảy ra.
- **Khóa lạc quan:** ghi thêm với `expectedVersion`; unique `(stream_id, version)` phân định hai người ghi cùng lúc.

Sự kiện là chuyện *nghiệp vụ đã xảy ra*, thì quá khứ: `MoneyWithdrawn`, không phải `AccountRowUpdated`. Loại sau là "CRUD sourcing": trả mọi chi phí, không được ý nghĩa.

### 3.4 Projection
Đọc sự kiện theo thứ tự toàn cục, cập nhật bảng đọc, lưu vị trí đã xử lý **cùng transaction** với bảng đọc (lũy đẳng miễn phí).

*Dựng lại:* sai hoặc cần dạng mới thì tạo bảng mới, chạy từ sự kiện 0, bắt kịp rồi đổi tên. Đây là điều hay nhất của ES. Tính trước thời gian: 500 triệu sự kiện ở 20.000/s = 7 giờ.

Projection **không được có tác dụng phụ**: gửi email trong projection thì dựng lại sẽ gửi lại toàn bộ email 3 năm.

**Bẫy thứ tự toàn cục:** `global_position` là identity thì có cùng lỗi bỏ sót như [`id > lastId` của outbox](../11-outbox-pattern/README.md).

### 3.5 Snapshot
Stream 50.000 sự kiện thì nạp chậm. Lưu trạng thái mỗi N sự kiện, nạp snapshot + phần sau. Snapshot là *cache*: xóa đi phải tính lại được. Trước khi thêm snapshot, hỏi xem stream có nên ngắn hơn không: đóng sổ theo tháng (`PeriodClosed` mang số dư) là cách kế toán đã dùng.

### 3.6 Event sourcing khó nhất ở đâu trong dài hạn?
1. **Đổi cấu trúc sự kiện.** Sự kiện 2023 vẫn phải đọc được năm 2030. Cách: thêm trường có mặc định; **upcaster** chuyển v1 → v2 lúc đọc; loại sự kiện mới. Không `UPDATE` sự kiện cũ.
2. **Luật đổi, lịch sử không đổi.** Đổi logic trong `evolve` là *viết lại quá khứ*: số dư cũ bỗng khác. Kết quả tính toán (phí, tỉ giá) phải nằm *trong* sự kiện, không tính lại khi replay.
3. **Xóa dữ liệu cá nhân.** Chỉ ghi thêm mâu thuẫn với quyền được xóa. Cách: để dữ liệu cá nhân ngoài sự kiện, chỉ giữ id; hoặc mã hóa bằng khóa riêng từng người rồi hủy khóa (crypto-shredding).
4. **Sửa lỗi dữ liệu.** Không có `UPDATE` cứu nguy: phải viết sự kiện điều chỉnh.
5. **Con người.** Mọi thành viên mới phải học; công cụ báo cáo quen thuộc không đọc được event store.

## 4. Code minh họa

### 4.1 Mức 1: chỉ tách lớp
```java
record OrderSummary(String id, String customerName, long total, String status) {}

List<OrderSummary> search(String status, int limit) {          // không nạp entity, không N+1
    return jdbc.query("""
        SELECT o.id, c.name, o.total, o.status FROM orders o JOIN customer c ON c.id = o.customer_id
        WHERE o.status = ? ORDER BY o.created_at DESC LIMIT ?""", ORDER_SUMMARY, status, limit);
}
```

### 4.2 Aggregate event-sourced
```java
sealed interface AccountEvent {
    record Opened(String owner) implements AccountEvent {}
    record Deposited(long amount) implements AccountEvent {}
    record Withdrawn(long amount, long fee) implements AccountEvent {}      // phí được CHỐT trong sự kiện
}

record Account(boolean open, long balance) {
    static final Account EMPTY = new Account(false, 0);

    Account evolve(AccountEvent event) {                                     // không kiểm tra luật
        return switch (event) {
            case AccountEvent.Opened e    -> new Account(true, 0);
            case AccountEvent.Deposited e -> new Account(open, balance + e.amount());
            case AccountEvent.Withdrawn e -> new Account(open, balance - e.amount() - e.fee());
        };
    }

    List<AccountEvent> withdraw(long amount, FeePolicy policy) {             // decide: luật nằm ở đây
        long fee = policy.feeFor(amount);
        if (!open) throw new AccountClosed();
        if (balance < amount + fee) throw new InsufficientFunds();
        return List.of(new AccountEvent.Withdrawn(amount, fee));
    }
}
```
```sql
CREATE TABLE event (
    stream_id text, version int, type text NOT NULL, payload jsonb NOT NULL,
    metadata jsonb NOT NULL, occurred_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (stream_id, version)           -- hai người cùng ghi version 8: một người nhận lỗi trùng khóa và thử lại
);
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Phí nằm trong sự kiện | biểu phí mới không làm đổi sao kê cũ | replay phải cho cùng kết quả |
| `evolve` không từ chối | chuyện đã xảy ra là đã xảy ra | luật mới không làm hỏng việc nạp dữ liệu cũ |
| `(stream_id, version)` là khóa chính | không rút quá số dư khi bấm hai lần | khóa lạc quan do DB bảo đảm |

### 4.3 Phương án 90%: bảng thường + lịch sử
```sql
UPDATE account SET balance = balance - 100 WHERE id = 42 AND balance >= 100;
INSERT INTO ledger_entry(account_id, amount, reason, reference) VALUES (42, -100, 'WITHDRAW', 'pay-88');
```
Cùng transaction. Có lịch sử, query dễ, ai cũng hiểu. Với đa số hệ, dừng ở đây.

### 4.4 Legacy corner
Bảng `_HIST` có trigger, Oracle Flashback, Hibernate Envers: ghi *cái gì* đổi, không ghi *vì sao*. Cải thiện rẻ: thêm cột `reason` và `reference`. Materialized view là CQRS mức 2 đã có sẵn từ lâu.

## 5. Quan sát & đo đạc
- Độ trễ projection (vị trí cuối − vị trí đã xử lý, đổi ra giây).
- Độ dài stream p99; thời gian nạp aggregate.
- Đối soát: dựng lại projection vào bảng tạm, so với bảng đang dùng.

## 6. Trade-offs & khi nào KHÔNG dùng
**Không dùng ES khi:** CRUD; nghiệp vụ chưa rõ và đang đổi; đội chưa ai vận hành; chỉ cần audit. **Cân nhắc khi:** sổ cái, giao dịch chứng khoán, bảo hiểm, nơi *cách đi tới* trạng thái quan trọng ngang trạng thái. Và chỉ cho module đó, không cho cả hệ.

## 7. Cạm bẫy production
1. **Dùng chung sự kiện nội bộ làm API** cho service khác — khóa cứng cấu trúc bên trong. Dịch sang sự kiện tích hợp riêng.
2. **Projection gửi email.**
3. **Kiểm tra unique trên projection** (email đã tồn tại?) — trễ, nên trùng. Dùng bảng giữ chỗ có unique.
4. **Kafka làm event store** — không có khóa lạc quan theo stream, không nạp hiệu quả một aggregate.
5. **Giao diện đọc projection ngay sau khi ghi** — thấy cũ.

## 8. Liên hệ thực tế công việc
- Tìm màn hình query nặng nhất. Mức CQRS thấp nhất nào giải quyết được?

## 9. Self-check — Explain-back
1. CQRS và ES khác nhau thế nào? Cho ví dụ có một mà không có cái kia.
2. Vì sao `evolve` không được kiểm tra luật?
3. Ba khó khăn dài hạn của ES.
4. Vì sao projection không được gửi email?
5. Khi nào bảng thường + ledger là đủ?

## 10. Cheatsheet 1 trang
- CQRS mức 1 trước. Mức 3 khi đo được là cần.
- decide có luật, evolve không luật; kết quả tính toán nằm trong sự kiện.
- Projection: vị trí + dữ liệu cùng transaction, không tác dụng phụ, dựng lại được.
- ES: chỉ phần lõi, chỉ khi lịch sử là sản phẩm.

## 11. Tài liệu tham khảo
- Martin Fowler — [CQRS](https://martinfowler.com/bliki/CQRS.html), [Event Sourcing](https://martinfowler.com/eaaDev/EventSourcing.html).
- Greg Young — *Versioning in an Event Sourced System*.
- Pat Helland — [Immutability Changes Everything](https://queue.acm.org/detail.cfm?id=2884038).
- Patterns: [CQRS](../../patterns/cqrs.md) · [Event sourcing](../../patterns/event-sourcing.md).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
