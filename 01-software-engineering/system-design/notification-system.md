---
id: SD-04
title: "Notification System"
domain: 01-software-engineering/system-design
phase: Y1Q4
kind: design
status: draft
prerequisites: []
related_lessons: [DIST-10]
related_existing: []
last_updated: 2026-12-25
---

# SD-04 · Notification System

> **TL;DR** — Hệ thống thông báo là một **đường ống có hàng đợi riêng cho từng kênh**, đứng giữa nghiệp vụ và những nhà cung cấp hay hỏng.
> - Tách hàng theo kênh *và* theo độ ưu tiên: OTP không được xếp sau 5 triệu email khuyến mãi.
> - Chống trùng bằng khóa nghiệp vụ `(sự kiện, người nhận, kênh)`, vẫn không thể tuyệt đối vì SMS đã gửi thì không rút lại được.
> - Provider chết: breaker + provider dự phòng + **hạn sống** của tin. OTP trễ 10 phút là vô dụng.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | System design |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | System Design |
| **Bài học liên quan** | [DIST-10](../distributed-systems/10-delivery-semantics/README.md) |

**Phạm vi bắt buộc**
- multi-channel (email/push/SMS)
- queue
- retry, DLQ
- template
- dedup
- user preferences
- rate limit theo user

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Đảm bảo không gửi trùng thông báo thế nào? → §5.1
- Xử lý provider SMS bị lỗi? → §5.2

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
Mỗi service tự gọi SMTP và SMS: không ai biết hôm nay một khách nhận bao nhiêu tin, khách tắt nhận tin ở chỗ này vẫn nhận từ chỗ kia, và nhà cung cấp SMS chậm thì *đặt hàng* cũng chậm. Cần một nơi chung.

## 2. Requirements
**Chức năng:** email, push, SMS, trong ứng dụng; mẫu nhiều ngôn ngữ; tôn trọng tùy chọn và giờ yên tĩnh; gửi theo lịch; gửi hàng loạt; tra được "tin này đã gửi chưa".
**Phi chức năng:** OTP tới provider trong 5 giây (p99); giao dịch trong 1 phút; tiếp thị trong vài giờ; không mất tin giao dịch; trùng < 0,01%.
**Không làm:** soạn chiến dịch, phân khúc khách hàng.

## 3. Initial Thinking
| | Tính | Kết quả |
| :--- | :--- | ---: |
| Tin giao dịch | 5 triệu đơn × 4 tin | 20 triệu/ngày ≈ 230/s, đỉnh 1.000/s |
| Tiếp thị | 10 triệu người trong 2 giờ | ~1.400/s |
| OTP | 1 triệu/ngày | 12/s, đỉnh 100/s |
| Lưu lịch sử 90 ngày | 30 triệu/ngày × 500 B × 90 | ~1,35 TB |
| SMS | 2 triệu/ngày × giả định 500 đ | **1 tỉ đồng/ngày** |

Kết luận: tải kỹ thuật vừa phải; **tiền SMS** và **giới hạn tốc độ của provider** mới là ràng buộc thật. Ưu tiên push trước, SMS chỉ khi cần.

## 4. Architecture Design + API
```mermaid
flowchart LR
    S[Service nghiệp vụ] -->|"sự kiện / lệnh"| I["Tiếp nhận<br/>+ khử trùng"]
    I --> P["Định tuyến:<br/>tùy chọn, giờ yên tĩnh, tần suất, kênh"]
    P --> QO[["otp"]] & QT[["transactional"]] & QM[["marketing"]]
    QO & QT & QM --> W["Worker theo kênh<br/>render mẫu"]
    W --> B["Breaker + giới hạn tốc độ"]
    B --> P1[Provider A]
    B --> P2[Provider B]
    P1 & P2 -.->|"webhook trạng thái"| H[(Lịch sử)]
    W --> D[["DLQ"]]
```
```http
POST /v1/notifications
{ "dedupKey": "order-42-shipped", "userId": "u7", "template": "order_shipped", "params": {"orderId": "42"},
  "category": "TRANSACTIONAL", "expiresAt": "2026-12-25T10:00:00Z" }
→ 202 {"id": "…"}      · gửi lại cùng dedupKey → 200, cùng id
GET /v1/notifications/{id} → trạng thái từng kênh
```
Người gọi nói *sự kiện gì*, không nói *kênh nào*: kênh là quyết định của định tuyến và người dùng.
```sql
CREATE TABLE delivery (
  dedup_key text, user_id text, channel text, state text NOT NULL,   -- QUEUED, SENDING, SENT, DELIVERED, FAILED, EXPIRED, SUPPRESSED
  provider text, provider_message_id text, attempts int NOT NULL DEFAULT 0, expires_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY (dedup_key, user_id, channel));
```

## 5. Deep Dive

### 5.1 Đảm bảo không gửi trùng thế nào?
Trùng đến từ ba nơi, mỗi nơi một lớp chặn:
1. **Bên gọi thử lại** → `dedupKey` do bên gọi đặt theo nghiệp vụ, khóa chính ở DB.
2. **Consumer xử lý lại** (Kafka at-least-once) → chuyển trạng thái có điều kiện: `UPDATE delivery SET state='SENDING' WHERE … AND state='QUEUED'`; 0 dòng thì dừng.
3. **Timeout khi gọi provider** → *không biết* đã gửi chưa. Provider có idempotency key: truyền khóa, gọi lại an toàn. Không có: hỏi trạng thái theo mã tham chiếu; không hỏi được thì **chọn theo loại tin**: OTP gửi lại (hai OTP giống nhau vô hại), tiếp thị thì bỏ.

Crash khi đang `SENDING`: job quét dòng `SENDING` quá 2 phút và xử lý như timeout.

Nói thẳng: *không thể bảo đảm tuyệt đối* ([DIST-10](../distributed-systems/10-delivery-semantics/README.md)). Mục tiêu là trùng hiếm và vô hại: nội dung nên lũy đẳng về nghĩa ("Đơn 42 đã giao", không phải "Bạn có thêm một đơn").

### 5.2 Xử lý provider SMS bị lỗi
| Lỗi | Làm gì |
| :--- | :--- |
| 429 | tôn trọng `Retry-After`, giảm tốc độ |
| 5xx, timeout | thử lại có backoff + jitter, tối đa tới `expiresAt` |
| 400, số sai | không thử lại; đánh dấu số hỏng |
| Tỉ lệ lỗi cao | **breaker mở → chuyển provider B** |
| Báo OK nhưng tin không tới | chỉ thấy qua webhook: tỉ lệ `DELIVERED/SENT` theo nhà mạng tụt → chuyển |

Trước mỗi lần gửi, kiểm tra `expiresAt`. Provider chết 20 phút rồi sống lại, không được xả 24.000 OTP đã hết hạn cho khách lúc nửa đêm.

Provider B phải được dùng *thường xuyên* (5% lưu lượng): đường dự phòng chưa từng chạy thì coi như không có. Cả hai chết: OTP đổi sang kênh khác (push, gọi thoại), và báo trên màn hình.

### 5.3 Ưu tiên
Ba topic/hàng riêng, worker riêng. Kafka không có độ ưu tiên trong một topic. Giới hạn tốc độ của provider cũng chia: dành sẵn 30% cho OTP, tiếp thị dùng phần còn lại.

### 5.4 Tùy chọn, tần suất, giờ yên tĩnh
Kiểm tra *lúc gửi*, không phải lúc nhận: khách có thể vừa hủy đăng ký. Loại bắt buộc (OTP, cảnh báo bảo mật) bỏ qua tùy chọn; tiếp thị thì không bao giờ. Giới hạn 3 tin tiếp thị/ngày/người bằng bộ đếm Redis ([SD-03](./rate-limiter.md)). Giờ yên tĩnh theo múi giờ người nhận → dời sang 8 giờ sáng, *rải đều*, đừng dồn đúng 8:00:00.

### 5.5 Mẫu
Mẫu có phiên bản, ngôn ngữ, bắt buộc khai báo tham số; thiếu tham số thì lỗi lúc *tiếp nhận*, không gửi "Xin chào {name}". Escape HTML cho email ([SEC-04](../security/04-injection-xss-csrf/README.md)). Tiếng Việt có dấu trong SMS dùng UCS-2: **70 ký tự mỗi đoạn** thay vì 160, tức có thể đắt gấp đôi, gấp ba.

## 6. Bottlenecks
1. Giới hạn tốc độ provider: hàng tiếp thị dài ra là *bình thường*; theo dõi thời gian dự kiến xong.
2. Bung danh sách 10 triệu người: chia theo trang 10.000, có con trỏ, chạy lại được.
3. Bảng lịch sử: partition theo ngày.
4. ×10: thêm partition/worker; nút cổ chai vẫn là provider và ngân sách.

## 7. Failure Handling
Service nghiệp vụ gửi qua [outbox](../distributed-systems/11-outbox-pattern/README.md) nên hệ thông báo chết không ảnh hưởng đặt hàng. Tin hỏng quá số lần → DLQ có màn hình phát lại, *vẫn kiểm tra hạn*. Có **công tắc dừng** cho từng chiến dịch: gửi nhầm 10 triệu người là sự cố tệ nhất của hệ này. Token push hết hiệu lực (`UNREGISTERED`): xóa ngay.

Theo dõi: tuổi tin cũ nhất từng hàng, tỉ lệ DELIVERED theo provider × nhà mạng, chi phí mỗi giờ, tỉ lệ hủy đăng ký.

## 8. Trade-offs
- Tập trung một hệ: nhất quán, nhưng là điểm phụ thuộc chung → outbox phía gọi.
- At-least-once + khử trùng: hiếm khi trùng; đổi lấy không mất.
- Hai provider SMS: thêm tích hợp và hợp đồng, đổi lấy OTP không chết theo một công ty.
- *Mua hay xây:* dưới vài trăm nghìn tin/ngày, dịch vụ có sẵn (SES, FCM, OneSignal…) cộng một lớp mỏng cho tùy chọn và khử trùng là đủ.

## 9. Final Summary
Tiếp nhận nhanh, xếp hàng theo ưu tiên và kênh, khóa nghiệp vụ chống trùng, hạn sống cho mỗi tin, breaker + provider dự phòng, công tắc dừng.

**Tự kiểm tra:** (1) Khách nhận hai SMS "đơn đã giao" cách nhau 40 giây: liệt kê các điểm nghi ngờ theo §5.1 và log cần xem ở mỗi điểm. (2) Tính số worker cho OTP: 100/s, mỗi lời gọi 400 ms, biên 2 lần. (3) Thiết kế bảng cho "gom 20 lượt thích thành một thông báo".
<details><summary>Gợi ý câu 2</summary>

Little: 100 × 0,4 = 40 lời gọi đồng thời → 80 với biên. Virtual thread nên vài instance là đủ; giới hạn thật là hạn mức provider.
</details>
