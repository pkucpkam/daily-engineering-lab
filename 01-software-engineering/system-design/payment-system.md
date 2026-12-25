---
id: SD-07
title: "Payment System"
domain: 01-software-engineering/system-design
phase: Y1Q4
kind: design
status: draft
prerequisites: []
related_lessons: [DIST-12]
related_existing: []
last_updated: 2026-12-25
---

# SD-07 · Payment System

> **TL;DR** — Hệ thanh toán chậm vài trăm ms thì được; sai một đồng thì không.
> - Ba trụ cột: **idempotency** (làm lại không trừ hai lần), **sổ kép** (mọi đồng đi đâu đều có dấu vết), **đối soát** (tự tìm ra chỗ sai trước khi khách tìm ra).
> - Timeout từ cổng thanh toán là **không biết**, không phải thất bại. Trạng thái đó phải tồn tại trong thiết kế.
> - Sổ cái chỉ ghi thêm. Sai thì lập bút toán đảo.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | System design |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | System Design |
| **Bài học liên quan** | [DIST-12](../distributed-systems/12-saga-pattern/README.md) |

**Phạm vi bắt buộc**
- idempotency
- ledger double-entry
- reconciliation
- trạng thái thanh toán
- tích hợp PSP
- exactly-once thực tế

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Thanh toán thành công nhưng tạo đơn thất bại? → §5.4
- Vì sao cần reconciliation hằng ngày? → §5.5

**Tài liệu gốc gợi ý**
- System Design Interview (Alex Xu) vol 1-2
- DDIA
- ByteByteGo
- High Scalability blog

**Gói đầu ra**
- [x] Toàn bộ file này theo [system-design-template](templates/system-design-template.md)
- [x] Estimation có số, ≥ 1 sơ đồ Mermaid, mục trade-off
- [x] _(tùy chọn)_ prototype trong thư mục `<slug>-prototype/` nếu brief có ý tưởng

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Problem Statement
Khách trả 500.000 đ qua ví/thẻ. Tiền phải trừ đúng một lần, đơn hàng phải biết, người bán được trả đúng phần, và cuối tháng kế toán khớp tới từng đồng với ngân hàng. Giữa đường: mạng đứt, webhook tới hai lần, PSP nói một đằng sao kê nói một nẻo.

## 2. Requirements
**Chức năng:** thu tiền qua nhiều PSP; hoàn tiền toàn phần/một phần; ghi sổ; trả tiền cho người bán; đối soát hằng ngày.
**Phi chức năng:** không trừ hai lần; không mất giao dịch; kiểm toán được 10 năm; sẵn sàng 99,95%; API < 1 giây không tính thời gian PSP.
**Không làm:** tự lưu số thẻ. Dùng trang/iframe của PSP để số thẻ không bao giờ chạm server mình: thu hẹp phạm vi PCI DSS đi rất nhiều.

## 3. Initial Thinking
| | Tính | Kết quả |
| :--- | :--- | ---: |
| Giao dịch | 2 triệu/ngày | 23/s, đỉnh sale ×20 ≈ 460/s |
| Bút toán | ~4 dòng mỗi giao dịch | 8 triệu/ngày ≈ 93/s, đỉnh 1.850/s |
| Dung lượng 10 năm | 8M × 300 B × 3.650 | ~8,8 TB |
| "Không biết" | 0,1% timeout | **2.000 giao dịch/ngày** |
| Sai lệch đối soát | 0,01% | 200 dòng/ngày cần người xem |

Kết luận: tải nhỏ, một PostgreSQL đủ sức. 2.000 trường hợp "không biết" mỗi ngày nghĩa là nó là *luồng chính*, không phải ngoại lệ. Partition sổ cái theo tháng.

## 4. Architecture Design + API
```mermaid
flowchart LR
    O[Order] -->|"POST /payments"| P[Payment service]
    P --> D[("PostgreSQL:<br/>payment, ledger, outbox")]
    P -->|"khóa = paymentId"| X[PSP]
    X -.->|webhook| W[Webhook receiver] --> D
    J["Job hỏi lại<br/>trạng thái UNKNOWN"] --> X
    D -->|outbox| K[Kafka] --> O
    S["File đối soát PSP / ngân hàng"] --> R[Đối soát] --> D
    R --> H[Hàng chờ người xử lý]
```
```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> PROCESSING: gửi PSP
    PROCESSING --> SUCCEEDED
    PROCESSING --> FAILED: bị từ chối RÕ RÀNG
    PROCESSING --> UNKNOWN: timeout
    UNKNOWN --> SUCCEEDED: hỏi lại / webhook / đối soát
    UNKNOWN --> FAILED: PSP xác nhận không có
    SUCCEEDED --> REFUNDED
```
```http
POST /v1/payments   Idempotency-Key: order-42-attempt-1
{ "orderId": "42", "amount": {"minorUnits": 500000, "currency": "VND"}, "method": "…" }
→ 201 {id, status: "PROCESSING"} · 409 cùng khóa khác nội dung
GET  /v1/payments/{id}
POST /v1/payments/{id}/refunds   Idempotency-Key: …
```
Tiền là **số nguyên theo đơn vị nhỏ nhất** kèm mã tiền tệ (VND không có số lẻ, USD có 2). Không bao giờ `double`.

## 5. Deep Dive

### 5.1 Idempotency ở mọi ranh giới
| Ranh giới | Khóa |
| :--- | :--- |
| Client → ta | `Idempotency-Key`, lưu kèm hash nội dung |
| Ta → PSP | `paymentId` |
| Webhook → ta | id sự kiện của PSP + chuyển trạng thái có điều kiện |
| Ta → Order | id sự kiện outbox |

Thêm chốt nghiệp vụ: `CREATE UNIQUE INDEX ON payment(order_id) WHERE status IN ('PROCESSING','UNKNOWN','SUCCEEDED')`: một đơn không thể có hai thanh toán cùng sống, kể cả khi client đổi khóa.

### 5.2 Sổ kép
Mỗi sự kiện là một nhóm bút toán có **tổng bằng 0**. Bán hàng 500.000, phí sàn 25.000, PSP thu 5.500:

| Tài khoản | Nợ | Có |
| :--- | ---: | ---: |
| Phải thu PSP | 494.500 | |
| Chi phí thanh toán | 5.500 | |
| Phải trả người bán | | 475.000 |
| Doanh thu phí sàn | | 25.000 |

Tổng 500.000 = 500.000.
```sql
CREATE TABLE ledger_entry (
  id bigint GENERATED ALWAYS AS IDENTITY, journal_id uuid NOT NULL, account_id bigint NOT NULL,
  amount bigint NOT NULL,                 -- dương = nợ, âm = có
  currency char(3) NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY (id));
REVOKE UPDATE, DELETE ON ledger_entry FROM payment_app;
CREATE UNIQUE INDEX ON journal (source_type, source_id);          -- một sự kiện, một lần ghi sổ
```
Kiểm tra tổng = 0 trước khi commit (constraint trigger `DEFERRABLE INITIALLY DEFERRED`). Số dư là *tổng của sổ*; giữ bảng số dư để đọc nhanh, cập nhật cùng transaction, và đối chiếu định kỳ. Tài khoản nóng (doanh thu sàn nhận mọi giao dịch): đừng `UPDATE` một dòng; tính gộp theo lô.

### 5.3 Webhook
Xác minh chữ ký trên *body thô* → lưu nguyên văn → trả 200 ngay → xử lý sau. Webhook tới **trùng, trễ, sai thứ tự, hoặc không tới**. Vì vậy: chuyển trạng thái một chiều có điều kiện; và coi webhook là *lời nhắc*: với số tiền lớn, gọi API của PSP để lấy trạng thái chính thức.

Webhook tới trước khi ta kịp lưu kết quả của lời gọi: bình thường. Lưu payment ở trạng thái `PROCESSING` *trước khi* gọi PSP.

### 5.4 Thanh toán thành công nhưng tạo đơn thất bại?
Tránh trước: **tạo đơn `PENDING_PAYMENT` rồi mới thu tiền**. Khi đó "tạo đơn thất bại" xảy ra lúc chưa mất đồng nào.

Vẫn còn trường hợp tiền về mà đơn không xác nhận được (hết hàng, đơn đã hủy vì quá giờ):
1. Payment ghi `SUCCEEDED` + sổ + outbox trong một transaction: *sự thật về tiền không phụ thuộc Order*.
2. Order nhận sự kiện (thử lại tới khi được, lũy đẳng). Order sập 2 giờ: tới muộn, không mất.
3. Order từ chối vì nghiệp vụ → phát `OrderRejected` → Payment **tự hoàn tiền**, khóa `refund-{paymentId}`. Đây là [saga](../distributed-systems/12-saga-pattern/README.md).
4. Khách thấy "đã nhận tiền, đang xác nhận đơn", không thấy "lỗi".

### 5.5 Vì sao cần đối soát hằng ngày?
Vì mọi cơ chế trên đều có thể có bug, và PSP cũng vậy. So ba nguồn: sổ của ta, file giao dịch của PSP, sao kê ngân hàng.

| Lệch | Nguyên nhân hay gặp | Xử lý |
| :--- | :--- | :--- |
| PSP có, ta không/`UNKNOWN` | timeout, mất webhook | cập nhật SUCCEEDED, chạy tiếp luồng đơn |
| Ta SUCCEEDED, PSP không | giả mạo webhook, bug, cắt ngày khác nhau | **dừng giao hàng**, điều tra |
| Khác số tiền | phí, tỉ giá, hoàn một phần | bút toán điều chỉnh có người duyệt |
| PSP có, ngân hàng chưa | thanh toán T+1, T+2 | chờ, theo dõi tuổi |

Hằng ngày chứ không hằng tháng: lỗi trừ hai lần phát hiện sau 1 ngày là 200 khách; sau 30 ngày là 6.000 khách và một cuộc khủng hoảng. File PSP cắt theo múi giờ của *họ*: nguồn lệch giả số một.

### 5.6 "Exactly-once" thực tế
= at-least-once + lũy đẳng ở mỗi ranh giới + đối soát bắt phần còn sót ([DIST-10](../distributed-systems/10-delivery-semantics/README.md)).

## 6. Bottlenecks
1. PSP là phần chậm nhất và hay hỏng nhất: timeout, breaker riêng từng PSP, định tuyến sang PSP khác *chỉ cho giao dịch mới*, không cho giao dịch `UNKNOWN`.
2. Dòng số dư nóng (§5.2).
3. Sale ×20: đủ sức; giới hạn thật là hạn mức của PSP.

## 7. Failure Handling
| Hỏng | Xử lý |
| :--- | :--- |
| PSP timeout | `UNKNOWN`; hỏi lại sau 10 s, 1', 5', 30', 2 h với cùng khóa; quá 24 h → người |
| App chết sau khi PSP trừ tiền | job thấy `PROCESSING` cũ → hỏi lại |
| DB failover | nhân bản **đồng bộ**: không được mất giao dịch đã xác nhận |
| Hoàn tiền thất bại | thử lại, rồi hàng chờ người; không bao giờ bỏ im |
| Nhân viên thao tác sai | hai người duyệt cho điều chỉnh tay; mọi thứ có audit |

Chỉ số nghiệp vụ: tỉ lệ thành công theo PSP × phương thức, tuổi `UNKNOWN` cũ nhất, tổng lệch chưa xử lý (đồng), sổ có cân không.

## 8. Trade-offs
- Nhất quán hơn sẵn sàng: DB nghi ngờ thì từ chối giao dịch mới.
- Sổ kép: nhiều dòng hơn, đổi lấy khả năng *chứng minh*.
- PostgreSQL một primary thay vì hệ phân tán: đủ tải, transaction thật.
- Trang thanh toán của PSP: ít tự do giao diện, đổi lấy gánh nặng PCI nhỏ.
- Hai PSP: tăng tỉ lệ thành công, nhân đôi công đối soát.

## 9. Final Summary
Tạo đơn trước, thu tiền sau. Lưu ý định trước, gọi sau. `UNKNOWN` là trạng thái hạng nhất. Sổ chỉ ghi thêm và luôn cân. Đối soát mỗi ngày.

**Tự kiểm tra:** (1) Viết bút toán hoàn 200.000 của giao dịch ở §5.2, phí sàn hoàn theo tỉ lệ, phí PSP *không* hoàn. (2) Client đổi Idempotency-Key khi bấm lại: chốt nào chặn? (3) PSP trả 200 "success" nhưng file đối soát không có: ba giả thuyết và cách kiểm tra.
<details><summary>Gợi ý câu 1</summary>

Nợ Phải trả người bán 190.000; Nợ Doanh thu phí sàn 10.000; Có Phải thu PSP 200.000. Cân 200.000. Chi phí thanh toán 5.500 giữ nguyên: sàn chịu.
</details>
