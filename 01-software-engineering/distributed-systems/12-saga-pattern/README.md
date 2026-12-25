---
id: DIST-12
title: "Saga: orchestration vs choreography"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-11]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# DIST-12 · Saga: orchestration vs choreography

> **TL;DR** — Khi một nghiệp vụ trải qua nhiều service, không có `ROLLBACK` chung. **Saga** = chuỗi transaction cục bộ, mỗi bước có một **hành động bù** (compensation) để hủy *về mặt nghiệp vụ*.
> - Saga cho Atomicity "cuối cùng", **không cho Isolation**: người khác thấy được trạng thái dở dang.
> - Chia bước thành: *bù được* → **điểm không quay lại (pivot)** → *phải thử tới khi được*. Đặt việc dễ thất bại và khó đảo ở đúng chỗ.
> - **Orchestration** (có nhạc trưởng) dễ theo dõi; **choreography** (phản ứng theo sự kiện) ít ràng buộc nhưng khó nhìn toàn cảnh.
> - Mọi bước và mọi bù đều phải lũy đẳng.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-11](../11-outbox-pattern/README.md) |

**Phạm vi bắt buộc**
- distributed transaction không dùng 2PC
- compensating transaction
- orchestration vs choreography
- semantic lock
- idempotency trong saga
- trạng thái saga

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Bước bồi hoàn thất bại thì làm gì? → §3.5
- Vì sao 2PC ít được dùng trong microservices? → §3.1

**Ý tưởng lab / demo**
- Saga Order → Inventory → Payment có lỗi ở bước Payment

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

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1, E2 | viết được bảng bước/bù và chỉ ra pivot |
| 2 (75') | §3.4–§4 | E3, E4 | vẽ được máy trạng thái có đủ nhánh lỗi |
| 3 (cuối tuần) | §5–§8 | [lab/](./lab/README.md), E5–E8 | crash orchestrator ở mọi điểm mà vẫn kết thúc đúng |

**Hướng tiếp cận:** bắt đầu từ bảng nghiệp vụ, không từ framework. Hỏi người làm nghiệp vụ: "khách trả tiền rồi mà hết hàng thì làm gì?". Câu trả lời của họ *chính là* compensation.

## 1. Vấn đề: tại sao phải biết cái này?

Đặt hàng: tạo đơn (Order) → giữ kho (Inventory) → trừ tiền (Payment) → tạo vận đơn (Shipping). Bốn DB. Bước 3 thất bại. Kho đã giữ hàng, không ai trả lại. Sau một tháng, 6% tồn kho bị giữ cho những đơn không tồn tại.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** đặt chuyến du lịch: vé máy bay, khách sạn, xe. Khách sạn hết phòng thì *gọi hủy* vé máy bay, có thể mất phí. Không ai quay ngược thời gian được.

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> STOCK_RESERVED: giữ kho OK
    PENDING --> REJECTED: hết hàng
    STOCK_RESERVED --> PAID: trừ tiền OK (pivot)
    STOCK_RESERVED --> RELEASING_STOCK: trừ tiền bị từ chối
    RELEASING_STOCK --> CANCELLED: đã trả kho
    PAID --> COMPLETED: tạo vận đơn, thử tới khi được
```
**Chỗ ẩn dụ không còn đúng:** bạn đặt vé thì nhớ mình đang ở bước nào. Orchestrator có thể crash; bước hiện tại phải nằm trong DB, không nằm trong đầu.

## 3. Cơ chế bên trong

### 3.1 Vì sao 2PC ít được dùng trong microservices?
2PC: coordinator hỏi "sẵn sàng chưa?" (prepare), mọi bên trả lời rồi mới ra lệnh commit. Vấn đề:
1. **Chặn:** đã prepare thì phải *giữ khóa* tới khi nghe lệnh. Coordinator chết ở giữa → khóa treo vô hạn (transaction in-doubt).
2. **Độ sẵn sàng nhân nhau:** mọi bên phải sống cùng lúc. 4 bên 99,9% → 99,6%.
3. **Độ trễ:** hai vòng mạng + fsync ở mỗi bên, trong lúc giữ khóa.
4. **Hỗ trợ:** Kafka, đa số NoSQL, API HTTP, cổng thanh toán đều không nói XA.

2PC vẫn hợp lý *bên trong* một hệ được thiết kế quanh nó (Spanner, CockroachDB: mỗi bên tham gia là một nhóm Raft nên không "chết" dễ dàng), hoặc hai DB trong một app server.

### 3.2 Bù không phải là rollback
| | Rollback | Compensation |
| :--- | :--- | :--- |
| Người khác thấy trạng thái giữa? | không | **có** |
| Dấu vết | không còn | còn: có đơn, có hoàn tiền |
| Luôn làm được? | có | không (email đã gửi) |
| Viết bởi | DB | bạn, cùng người làm nghiệp vụ |

Ba loại bước:
- **Compensatable:** hủy được (giữ kho).
- **Pivot:** quyết định sống chết của saga. Xong nó là chỉ đi tới.
- **Retriable:** sau pivot, *bắt buộc* cuối cùng thành công (tạo vận đơn, gửi email).

Xếp thứ tự: việc dễ thất bại và rẻ để hủy đứng trước; việc khó hủy càng muộn càng tốt. Thanh toán: dùng *authorize* (giữ tiền, hủy miễn phí) trước, *capture* làm pivot.

### 3.3 Orchestration và choreography
```mermaid
flowchart LR
    subgraph O["Orchestration"]
      OS[Order Saga] -->|lệnh| I1[Inventory]
      OS -->|lệnh| P1[Payment]
      I1 -.->|kết quả| OS
      P1 -.->|kết quả| OS
    end
    subgraph C["Choreography"]
      O2[Order] -->|OrderPlaced| I2[Inventory]
      I2 -->|StockReserved| P2[Payment]
      P2 -->|PaymentFailed| I2
    end
```
Choreography hợp với 2–3 bước. Từ 4 bước trở lên hoặc có nhánh, luồng nằm rải trong nhiều repo và không ai trả lời được "đơn này đang ở đâu". So sánh đầy đủ ở [CD-06](../../concept-decisions/saga-orchestration-vs-choreography.md).

### 3.4 Thiếu isolation, và cách chống
| Dị thường | Ví dụ | Đối sách |
| :--- | :--- | :--- |
| Lost update | khách hủy đơn trong lúc saga đang trừ tiền | **semantic lock**: trạng thái `*_PENDING` chặn thao tác khác |
| Dirty read | báo cáo tính cả đơn sắp bị hủy | chỉ đọc trạng thái cuối; hoặc sắp lại thứ tự bước |
| Non-repeatable | giá đổi giữa hai bước | chụp giá vào đơn từ đầu; so `version` |

Đối sách khác: *cập nhật giao hoán* (cộng/trừ thay cho gán), *đọc lại trước khi ghi*.

### 3.5 Bước bù (compensation) thất bại thì làm gì?
1. **Thử lại vô hạn với backoff.** Bù phải được thiết kế để *không thể bị từ chối vì nghiệp vụ*: "trả kho" không được có điều kiện nào ngoài "đã giữ chưa".
2. Bù **lũy đẳng**: gọi mười lần như một.
3. **Bù cho thứ chưa xảy ra:** lệnh "trả kho" tới *trước* lệnh "giữ kho" bị trễ. Phải ghi nhận "đã hủy" để lệnh giữ đến sau bị từ chối (tombstone). Bỏ sót điểm này là lỗi phổ biến nhất.
4. Quá N lần hoặc quá T phút → trạng thái `NEEDS_ATTENTION`, cảnh báo, có màn hình cho người xử lý. **Con người là tầng bù cuối cùng**, và phải được thiết kế như một phần hệ thống.
5. Không bao giờ bù một bước bù.

### 3.6 Timeout trong saga
Timeout của Payment nghĩa là *không biết*. Bù ngay (trả kho, hủy đơn) trong khi tiền đã trừ là sai. Hỏi lại trạng thái bằng khóa; rồi mới quyết. Nếu buộc phải kết thúc: hủy tiền bằng lệnh *void theo khóa*, có hiệu lực cả khi lệnh trừ tới sau.

## 4. Code minh họa

### 4.1 Orchestrator bền
```java
/** Mỗi lời gọi: đọc trạng thái, làm đúng một bước chuyển, lưu trạng thái + lệnh kế tiếp trong MỘT transaction. */
@Transactional
public void onReply(SagaReply reply) {
    OrderSaga saga = sagas.findForUpdate(reply.sagaId());
    if (!saga.isExpecting(reply.step())) return;                 // trả lời trùng hoặc đến muộn
    switch (saga.state()) {
        case RESERVING_STOCK -> {
            if (reply.succeeded()) advance(saga, State.CHARGING, new ChargePayment(saga.id(), saga.amount()));
            else finish(saga, State.REJECTED);
        }
        case CHARGING -> {
            if (reply.succeeded()) advance(saga, State.CREATING_SHIPMENT, new CreateShipment(saga.id()));
            else advance(saga, State.RELEASING_STOCK, new ReleaseStock(saga.id()));
        }
        case RELEASING_STOCK   -> finish(saga, State.CANCELLED);
        case CREATING_SHIPMENT -> finish(saga, State.COMPLETED);
        default -> log.warn("Saga {} ở {} nhận {}", saga.id(), saga.state(), reply.step());
    }
}

private void advance(OrderSaga saga, State next, Command command) {
    saga.moveTo(next, clock.instant().plus(STEP_TIMEOUT));       // job quét deadline để gửi lại
    outbox.append(command);                                      // cùng transaction: xem DIST-11
}
```

### 4.2 Giữ kho có tombstone
```sql
CREATE TABLE reservation (saga_id uuid PRIMARY KEY, sku text, quantity int, state text NOT NULL);
```
```java
@Transactional
void release(UUID sagaId, String sku) {
    int created = jdbc.update("INSERT INTO reservation VALUES (?, ?, 0, 'CANCELLED') ON CONFLICT DO NOTHING", sagaId, sku);
    if (created == 1) return;                       // hủy tới trước: để lại bia mộ, lệnh giữ đến sau sẽ bị chặn
    Integer quantity = jdbc.query("UPDATE reservation SET state = 'CANCELLED' WHERE saga_id = ? AND state = 'RESERVED' RETURNING quantity",
            rs -> rs.next() ? rs.getInt(1) : null, sagaId);
    if (quantity != null) stock.add(sku, quantity); // chỉ trả đúng một lần
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Trạng thái + lệnh cùng transaction | đơn không bao giờ kẹt vì server chết | outbox chống dual write |
| `isExpecting` | không giao hàng hai lần | tin at-least-once |
| Tombstone | kho không bị giữ cho đơn đã hủy | không có thứ tự giữa hai lệnh |

### 4.3 Dùng engine
Temporal, Camunda, AWS Step Functions lưu trạng thái, retry, timeout hộ bạn. Đáng dùng khi có nhiều saga hoặc bước kéo dài nhiều ngày. Với một saga 4 bước, bảng + outbox là đủ.

### 4.4 Legacy corner
BPEL/BPM và quy trình "trạng thái hồ sơ" trong hệ cũ chính là saga: có cột `STATUS`, có job xử lý hồ sơ treo, có màn hình cho nhân viên sửa tay. Thứ thường thiếu: ràng buộc chuyển trạng thái (`UPDATE … WHERE status = :expected`) và danh sách *ai được bù cái gì*.

## 5. Quan sát & đo đạc
- Số saga theo trạng thái và **tuổi**: `CHARGING` > 5 phút là bất thường.
- Tỉ lệ bù; số `NEEDS_ATTENTION`.
- Correlation id = saga id trong mọi log và trace.
- Đối soát: tổng `RESERVED` trong kho = tổng đơn đang chờ.

## 6. Trade-offs & khi nào KHÔNG dùng
**Câu hỏi đầu tiên: có thật sự cần hai DB không?** Nếu Order và Inventory luôn đổi cùng nhau, có lẽ chúng là *một* service và một `@Transactional` là đủ ([ARCH-11](../../backend-architecture/11-modular-monolith-vs-microservices/README.md)). Saga là giá của ranh giới, không phải tính năng.

## 7. Cạm bẫy production
1. **Không có timeout ở trạng thái chờ** — saga treo mãi mãi.
2. **Bù theo thứ tự xuôi** — nên bù ngược thứ tự đã làm.
3. **Coi timeout là thất bại** ở bước tiền.
4. **Đổi luồng saga khi còn saga đang chạy** — lưu version định nghĩa trong từng saga.
5. **Email "đặt hàng thành công" trước pivot.**

## 8. Liên hệ thực tế công việc
- Tìm một luồng ghi vào hai hệ thống. Viết bảng: bước, bù, ai xử lý khi bù hỏng. Ô trống là việc hiện đang do tổng đài làm.

## 9. Self-check — Explain-back
1. Saga mất chữ nào trong ACID, và hậu quả?
2. Pivot là gì? Trong luồng đặt hàng nó ở đâu?
3. Bù thất bại thì làm gì, theo thứ tự?
4. Vì sao cần tombstone?
5. Hai lý do 2PC không hợp microservices.

## 10. Cheatsheet 1 trang
- Bảng: bước · bù · loại (bù được / pivot / thử mãi).
- Trạng thái trong DB, lệnh qua outbox, trả lời lũy đẳng.
- Bù: lũy đẳng, không bị từ chối, có tombstone, có người.
- Timeout ở tiền = hỏi lại, không đoán.

## 11. Tài liệu tham khảo
- Garcia-Molina & Salem — *Sagas* (1987).
- Chris Richardson — [Saga pattern](https://microservices.io/patterns/data/saga.html); *Microservices Patterns*, chương 4.
- Pat Helland — *Life beyond Distributed Transactions*.
- [Pattern: Saga](../../patterns/saga.md).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
