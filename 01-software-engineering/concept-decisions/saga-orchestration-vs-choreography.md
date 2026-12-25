---
id: CD-06
title: "Saga: Orchestration vs Choreography"
domain: 01-software-engineering/concept-decisions
phase: Y1Q4
kind: decision
status: draft
prerequisites: []
related_lessons: [DIST-12]
related_existing: []
last_updated: 2026-12-25
---

# CD-06 · Saga: Orchestration vs Choreography

> **TL;DR** — **Choreography:** mỗi service nghe sự kiện và tự quyết. **Orchestration:** một nơi ra lệnh từng bước và nhớ trạng thái.
> - 2–3 bước, không rẽ nhánh → choreography.
> - ≥ 4 bước, có bù, có timeout, có tiền → orchestration.
> - Câu hỏi quyết định: lúc 3 giờ sáng, ai trả lời được "đơn 42 đang kẹt ở đâu"?

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Concept decision |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Concept Decisions |
| **Bài học liên quan** | [DIST-12](../distributed-systems/12-saga-pattern/README.md) |

**Phạm vi bắt buộc**
- coupling
- khả năng quan sát
- độ phức tạp

**Tài liệu gốc gợi ý**
- DDIA
- PostgreSQL docs
- HikariCP wiki "About Pool Sizing"

**Gói đầu ra**
- [x] Toàn bộ file này theo [concept-decision-template](templates/concept-decision-template.md)
- [x] Bảng so sánh + Final Decision Rule; ưu tiên số đo từ lab liên quan

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Problem Context
Một nghiệp vụ trải qua nhiều service, không có transaction chung. Bạn đã chọn saga ([DIST-12](../distributed-systems/12-saga-pattern/README.md)); còn lại là *ai điều phối*. Cả hai cách đều cần bước lũy đẳng, bước bù, và outbox; quyết định này không miễn cho bạn thứ nào trong đó.

## 2. Options
- **A. Choreography:** Order phát `OrderPlaced` → Inventory phát `StockReserved` → Payment phát `PaymentCompleted`…
- **B. Orchestration tự viết:** một bảng trạng thái + outbox trong service sở hữu nghiệp vụ.
- **C. Orchestration bằng engine:** Temporal, Camunda, AWS Step Functions.

## 3. Key Differences
| Tiêu chí | A. Choreography | B. Tự viết | C. Engine |
| :--- | :--- | :--- | :--- |
| Luồng nằm ở | rải trong N repo | một lớp | một workflow |
| "Đang kẹt ở đâu?" | ghép log/trace | `SELECT state` | giao diện có sẵn |
| Thêm bước ở giữa | sửa ít nhất 2 service, đổi ai nghe ai | sửa một chỗ | sửa một chỗ + versioning |
| Thêm người *chỉ nghe* | không ai phải sửa | phát thêm sự kiện | như B |
| Ràng buộc | qua sự kiện; ngầm, dễ thành vòng | orchestrator biết API các bên | như B |
| Timeout, thử lại | mỗi nơi tự làm | bạn làm một lần | có sẵn |
| Bước bù | mỗi service nghe đúng sự kiện thất bại | tường minh | tường minh |
| Điểm hỏng chung | broker | broker + service đó | engine (phải HA) |
| Test cả luồng | cần nhiều service | giả lập các bên | có khung test tua thời gian |

## 4. Real-world Trade-offs
**"Ít coupling" của choreography thường là coupling bị giấu đi.** Inventory phải biết rằng `PaymentFailed` nghĩa là trả kho: nó đã phụ thuộc vào Payment, chỉ là không có trong `import`.

**Số tương tác tăng nhanh.** Với 5 bước, mỗi bước có thể thất bại, các bước trước phải nghe các sự kiện thất bại phía sau: 4 + 3 + 2 + 1 = 10 quan hệ, không ai vẽ ra.

**Orchestrator có thể phình thành "god service"**: luật giá, luật kho chui vào đó. Giữ kỷ luật: nó biết *thứ tự*, không biết *nội dung* từng bước.

**Engine** đáng tiền khi có nhiều workflow, bước chờ nhiều ngày, hoặc cần giao diện vận hành. Giá: hạ tầng mới, và mô hình lập trình mới (với Temporal, code workflow phải *tất định*: không gọi `now()` hay random trực tiếp).

**Sự kiện có tên mệnh lệnh** (`ReserveStockRequested` phát lên topic chung) là orchestration trá hình mà không có nơi nào giữ trạng thái: gom nhược điểm của cả hai.

## 5. Production Scenarios
| Tình huống | Chọn | Vì sao |
| :--- | :--- | :--- |
| Đơn xong → email, tích điểm, phân tích | A | không ai cần kết quả của nhau, không có bù |
| Đặt hàng: kho → tiền → vận đơn | B | có bù, có timeout, có tiền |
| Mở tài khoản: eKYC, duyệt tay, 3 ngày | C | chờ dài, có người tham gia |
| 2 bước giữa 2 service của một đội | A | đủ nhỏ để nhớ trong đầu |
| 15 quy trình, 6 đội | C | chuẩn hóa vận hành |

**Kết hợp thường là đáp án:** orchestration cho phần lõi phải đúng; khi xong, phát `OrderCompleted` và các việc phụ dùng choreography.

## 6. Common Mistakes
1. Chọn choreography cho luồng 6 bước vì "microservices phải hướng sự kiện".
2. Orchestrator gọi HTTP đồng bộ lần lượt và giữ trạng thái *trong RAM*: crash là mất.
3. Không có deadline ở trạng thái chờ, ở cả hai cách.
4. Vòng lặp sự kiện: A → B → A.
5. Đổi workflow khi còn hàng nghìn phiên đang chạy, không có phiên bản.
6. Không có saga id xuyên suốt log và trace.

## 7. Final Decision Rule
```text
1. Có thể gộp thành một transaction trong một service?          → đừng dùng saga.
2. Các bước sau có cần bù khi bước khác hỏng?  Không            → A.
3. ≤ 3 bước, một đội, một đường thất bại?                       → A được; viết sơ đồ vào README.
4. ≥ 4 bước, hoặc có tiền, hoặc cần trả lời "đang ở đâu"?       → B.
5. ≥ 3 workflow như vậy, hoặc bước chờ > 1 ngày, hoặc có người duyệt? → C.
```

## 8. Lesson Learned
Choreography dễ *bắt đầu*, orchestration dễ *vận hành*. Chi phí của choreography tới muộn, dưới dạng những buổi điều tra không ai có đủ bức tranh.

**Tự kiểm tra:** vẽ luồng bất đồng bộ dài nhất trong hệ của bạn mà không mở code. Nếu phải mở hơn ba repo để vẽ xong, bạn đã có câu trả lời.
