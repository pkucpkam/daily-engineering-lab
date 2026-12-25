---
id: SD-05
title: "Ticket Booking"
domain: 01-software-engineering/system-design
phase: Y1Q4
kind: design
status: draft
prerequisites: []
related_lessons: [DB-12]
related_existing: []
last_updated: 2026-12-25
---

# SD-05 · Ticket Booking

> **TL;DR** — Bán vé là bài toán *tranh chấp trên rất ít dòng dữ liệu*, không phải bài toán nhiều dữ liệu.
> - **Giữ chỗ tạm** (hold có hạn) tách "chọn ghế" khỏi "trả tiền"; người bỏ cuộc thì ghế tự nhả.
> - Một câu `UPDATE … WHERE` có điều kiện trên PostgreSQL là nguồn sự thật. Redis chỉ để *chặn bớt người*.
> - 50.000 người tranh 1.000 vé: 49.000 người **phải** nhận câu trả lời "hết" thật nhanh. Phòng chờ ảo làm việc đó.
> - Hết hạn giữ chỗ được kiểm tra *trong câu truy vấn*, không phụ thuộc job dọn dẹp.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | System design |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | System Design |
| **Bài học liên quan** | [DB-12](../database/12-row-locks-skip-locked/README.md) |

**Phạm vi bắt buộc**
- concurrency trên ghế
- giữ chỗ tạm (hold + TTL)
- locking strategy
- flash sale
- thanh toán

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- 50.000 người tranh 1.000 vé cùng lúc? → §5.3
- Giữ chỗ hết hạn xử lý thế nào? → §5.2

**Ý tưởng lab / demo**
- Lab benchmark 3 chiến lược locking (gắn với lab bắt buộc Q2)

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
Mở bán 10:00. 10:00:00 có 50.000 người bấm. 1.000 ghế, mỗi ghế có số. Yêu cầu tuyệt đối: **không bán một ghế cho hai người**. Yêu cầu gần như ngang hàng: người không mua được phải biết sớm, và hệ không sập.

## 2. Requirements
**Chức năng:** xem sơ đồ ghế; giữ tối đa 4 ghế trong 10 phút; thanh toán; phát vé; hủy.
**Phi chức năng:** không bán trùng; giữ chỗ p99 < 500 ms cho người *đã vào*; sơ đồ ghế được phép trễ 2–3 giây; công bằng tương đối (đến trước vào trước).
**Không làm:** định giá động, bán lại vé.

## 3. Initial Thinking
| | Tính | Kết quả |
| :--- | :--- | ---: |
| Người lúc mở bán | 50.000 trong ~10 s | 5.000 người/s |
| Request | mỗi người tải trang + sơ đồ + thử giữ | 20.000–50.000 QPS trong 1 phút |
| Ghi *có ích* | 1.000 ghế / ~300 lượt giữ thành công | **vài trăm lệnh ghi** |
| Dung lượng một sự kiện | 1.000 ghế × 200 B | 200 KB |
| Thanh toán | 300 giao dịch trong 10 phút | 0,5/s |

Kết luận: 99% công việc là nói "không". Không cần sharding, không cần NoSQL. Cần **giảm số người chạm tới DB** và **làm mỗi lần chạm thật ngắn**.

## 4. Architecture Design + API
```mermaid
flowchart LR
    U[50.000 người] --> CDN["CDN: trang tĩnh"]
    U --> WR["Phòng chờ ảo<br/>thả 200 người/s"]
    WR -->|"vé vào có chữ ký"| API[Booking API]
    API --> C["Cache sơ đồ ghế, 1–2 s"]
    API --> DB[("PostgreSQL<br/>nguồn sự thật")]
    API --> PAY[Payment]
    PAY -.->|webhook| API
    J["Job dọn hold hết hạn"] --> DB
```
```mermaid
stateDiagram-v2
    AVAILABLE --> HELD: giữ (hết hạn sau 10')
    HELD --> AVAILABLE: hết hạn / bỏ
    HELD --> PAYING: bắt đầu thanh toán
    PAYING --> SOLD: tiền về
    PAYING --> AVAILABLE: thanh toán thất bại CHẮC CHẮN
```
```http
GET  /events/{id}/seats                    → sơ đồ, Cache-Control: max-age=2
POST /events/{id}/holds {"seatIds":["A1","A2"]}   Idempotency-Key  → 201 {holdId, expiresAt} · 409 {taken:["A2"]}
POST /holds/{id}/checkout                  → 202 {paymentUrl}
DELETE /holds/{id}
```

## 5. Deep Dive

### 5.1 Ba chiến lược khóa
```sql
CREATE TABLE seat (event_id bigint, seat_no text, state text NOT NULL, hold_id uuid, held_until timestamptz, PRIMARY KEY (event_id, seat_no));
```
**A. Khóa bi quan:** `SELECT … FOR UPDATE` rồi kiểm tra trong Java, rồi `UPDATE`. Đúng; giữ khóa suốt thời gian xử lý trong app; người đến sau xếp hàng, chiếm connection.

**B. Lạc quan / cập nhật có điều kiện (chọn):**
```sql
UPDATE seat SET state = 'HELD', hold_id = :hold, held_until = now() + interval '10 minutes'
WHERE event_id = :event AND seat_no = ANY(:seats)
  AND (state = 'AVAILABLE' OR (state = 'HELD' AND held_until < now()));
```
Số dòng = số ghế xin → commit; ít hơn → **rollback cả**, trả 409. Một lượt mạng, khóa giữ vài ms.

**Deadlock:** hai người xin (A1, A2) và (A2, A1) cùng lúc có thể khóa chéo, vì `UPDATE` không hứa thứ tự. Sắp trước: `WITH s AS (SELECT … WHERE seat_no = ANY(:seats) ORDER BY seat_no FOR UPDATE)`; hoặc bắt lỗi `40P01` và thử lại một lần.

**C. Redis:** `SET seat:A1 holdId NX EX 600`. Nhanh nhất, nhưng failover có thể mất hold và bán trùng. Dùng làm *lớp chặn trước*, DB vẫn quyết.

| | A | B | C + B |
| :--- | :--- | :--- | :--- |
| Đúng | có | có | có, nhờ B |
| Thời gian giữ khóa DB | cả đoạn xử lý | vài ms | rất ít người tới DB |
| Độ phức tạp | thấp | thấp | thêm Redis và lệch trạng thái |

**Đo trước khi tin** (lab cuối bài). Bắt đầu với B.

Vé *không có số ghế* (đứng): tồn kho là một con số → một dòng nóng. Tách 1.000 vé thành 20 dòng × 50, hoặc tạo 1.000 dòng rồi `FOR UPDATE SKIP LOCKED LIMIT 1`.

### 5.2 Giữ chỗ hết hạn xử lý thế nào?
Ghế hết hạn phải tự dùng được, *kể cả khi job dọn chết*. Vì vậy điều kiện `held_until < now()` nằm ngay trong câu giữ chỗ. Job chỉ để sơ đồ ghế đẹp và báo cáo đúng.

Dùng `now()` của DB, một đồng hồ duy nhất ([DIST-07](../distributed-systems/07-time-clocks-ordering/README.md)).

**Khe nguy hiểm:** khách trả tiền ở giây 599, webhook về giây 605, ghế đã sang người khác. Cách xử lý:
1. Khi bấm thanh toán: `HELD → PAYING` và gia hạn thêm 15 phút, chỉ khi hold còn hiệu lực. `PAYING` *không* tự nhả theo giờ.
2. Phiên thanh toán ở PSP có hạn *ngắn hơn* (10 phút).
3. Quá hạn mà không có tin: **hỏi PSP**, rồi mới nhả. Timeout không phải là thất bại.
4. Vẫn lọt (tiền về, ghế mất): tự động hoàn tiền + xin lỗi. Viết sẵn luồng này.

### 5.3 50.000 người tranh 1.000 vé cùng lúc?
Bốn lớp, mỗi lớp chặn bớt:
1. **CDN** phục vụ trang và sơ đồ tĩnh. Nút "Mua" kích hoạt theo giờ *server*.
2. **Phòng chờ ảo:** vào trước 10:00 thì bốc số ngẫu nhiên lúc mở, sau đó theo thứ tự. Thả 200 người/s. Người tới lượt nhận token ký, hạn 5 phút; API từ chối request không có token.
3. **Dừng thả khi gần hết:** 1.000 ghế, mỗi người ~3 ghế → chỉ khoảng 350 người mua được, tính cả bỏ cuộc thả ~1.500 người. 48.500 người còn lại thấy "đã hết, vào danh sách chờ" sau *vài chục giây*, thay vì F5 trong 20 phút.
4. **Giới hạn đồng thời ở API:** pool 30 connection, mỗi lần giữ 5 ms → lý thuyết 6.000 lượt/s, thừa cho 200 người/s.

Chống bot: giới hạn theo tài khoản/thẻ, CAPTCHA lúc vào phòng chờ, tối đa 4 vé mỗi tài khoản bằng ràng buộc trong DB.

### 5.4 Thanh toán
Webhook lũy đẳng, `UPDATE … SET state='SOLD' WHERE hold_id = :hold AND state='PAYING'`; vé phát qua outbox. Chi tiết ở [SD-07](./payment-system.md).

## 6. Bottlenecks
- Vài ghế đẹp (hàng đầu) bị tranh dữ dội → gợi ý "ghế tốt nhất còn trống" do server chọn, giảm 409.
- Sơ đồ ghế: 50.000 người tải lại → cache 2 giây, chỉ gửi ghế đổi trạng thái.
- 100 sự kiện cùng giờ: phân theo `event_id`, chúng độc lập với nhau.

## 7. Failure Handling
| Hỏng | Xử lý |
| :--- | :--- |
| API chết giữa chừng | hold tự hết hạn |
| Mất response khi giữ | `Idempotency-Key` trả lại cùng hold |
| PSP chậm | giữ `PAYING`, báo "đang xác nhận" |
| DB failover | tạm dừng thả người; nhân bản đồng bộ để không mất ghế đã bán |
| Phòng chờ chết | cho qua có giới hạn đồng thời, hoặc dừng bán: quyết *trước* sự kiện |

Đối soát sau sự kiện: số `SOLD` = số vé phát = số giao dịch thành công.

## 8. Trade-offs
- Giữ chỗ 10 phút: khách thoải mái; ghế "chết" 10 phút khi người ta bỏ cuộc. Sự kiện nóng: 5 phút.
- Phòng chờ: thêm hệ thống, đổi lấy công bằng và tải biết trước.
- PostgreSQL thay Redis làm sự thật: chậm hơn vài ms, không bao giờ bán trùng vì failover.
- Sơ đồ trễ 2 giây: đôi khi bấm vào ghế vừa mất.

## 9. Final Summary
Tính đúng nằm trong *một câu UPDATE*; khả năng chịu tải nằm ở *việc không cho 49.000 người chạm vào câu đó*.

**Lab so ba chiến lược (tự làm, 2 giờ):** 1.000 ghế, 200 virtual thread, mỗi luồng xin 1–3 ghế ngẫu nhiên theo phân bố lệch (ghế đẹp được chọn nhiều), tới khi hết.

| Chiến lược | Thời gian bán hết | p99 | 409 | Deadlock | Ghế bán trùng |
| :--- | ---: | ---: | ---: | ---: | ---: |
| `SELECT` rồi `UPDATE` không khóa | | | | | |
| A. `FOR UPDATE` | | | | | |
| B. `UPDATE` có điều kiện | | | | | |
| C. Redis + B | | | | | |

Kỳ vọng duy nhất chắc chắn: dòng đầu có ghế trùng, ba dòng sau bằng 0. Các cột khác hãy đo. Liên quan: [DB-12 Row locks](../database/12-row-locks-skip-locked/README.md).

**Câu hỏi mở rộng:** (1) Hai người ngồi cạnh nhau: tìm hai ghế liền kề còn trống bằng SQL thế nào? (2) Cho hoàn vé tới 24 giờ trước giờ diễn: vẽ lại máy trạng thái.
