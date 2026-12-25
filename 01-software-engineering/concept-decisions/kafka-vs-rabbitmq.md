---
id: CD-05
title: "Kafka vs RabbitMQ"
domain: 01-software-engineering/concept-decisions
phase: Y1Q4
kind: decision
status: draft
prerequisites: []
related_lessons: [DIST-08]
related_existing: []
last_updated: 2026-12-25
---

# CD-05 · Kafka vs RabbitMQ

> **TL;DR** — Kafka là **log**: giữ lại, đọc lại được, nhiều nhóm đọc độc lập, thứ tự theo partition. RabbitMQ là **hàng đợi**: định tuyến linh hoạt, giao từng việc, xong thì xóa.
> - Sự kiện mà nhiều bên quan tâm, cần phát lại, lưu lượng lớn → Kafka.
> - Công việc cần làm một lần, có ưu tiên, có trễ, có thử lại từng cái → RabbitMQ.
> - Vài trăm việc mỗi phút và đã có PostgreSQL → chưa cần cái nào.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Concept decision |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Concept Decisions |
| **Bài học liên quan** | [DIST-08](../distributed-systems/08-kafka-architecture/README.md) |

**Phạm vi bắt buộc**
- log vs queue
- ordering
- replay
- routing
- vận hành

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
Cả hai đều "gửi tin bất đồng bộ", nên hay bị so như hai nhãn hiệu của một thứ. Khác biệt gốc: ai nhớ *đã đọc tới đâu*. RabbitMQ nhớ từng tin cho từng hàng. Kafka không nhớ gì về từng tin; consumer giữ một con số. Mọi khác biệt khác suy ra từ đó. Nền tảng: [DIST-08](../distributed-systems/08-kafka-architecture/README.md), [DIST-09](../distributed-systems/09-kafka-consumer-groups/README.md).

## 2. Options
- **A. Kafka** (KRaft, 3+ broker), hoặc bản quản lý sẵn.
- **B. RabbitMQ** với *quorum queue* (dựa trên Raft). RabbitMQ cũng có *streams*, một dạng log, cho nhu cầu nhẹ.
- **C. Bảng `jobs` trong PostgreSQL** với `SKIP LOCKED`.

## 3. Key Differences
| Tiêu chí | A. Kafka | B. RabbitMQ (quorum queue) | C. PostgreSQL |
| :--- | :--- | :--- | :--- |
| Mô hình | log chia partition | hàng đợi + exchange | bảng |
| Sau khi đọc | vẫn còn tới hết retention | xóa khi ack | tùy bạn |
| Phát lại từ tuần trước | **có** | không | nếu còn lưu |
| Nhiều nhóm đọc cùng dữ liệu | miễn phí | mỗi nhóm một hàng, một bản sao | tự làm |
| Thứ tự | trong partition | trong hàng, *mất* khi nhiều consumer hoặc requeue | theo truy vấn |
| Song song tối đa | số partition | số consumer tùy ý | số worker |
| Một tin lỗi | chặn partition, phải tự làm retry topic/DLQ | ack/nack từng tin, DLX có sẵn | cột trạng thái |
| Định tuyến | theo topic/key | direct, topic, fanout, headers | SQL |
| Tin trễ, TTL, ưu tiên | không có sẵn | TTL + DLX, plugin trễ; ưu tiên tùy loại hàng | `run_at`, `priority` |
| Thông lượng | rất cao (hàng trăm MB/s mỗi broker) | hàng chục nghìn tin/s | hàng nghìn/s |
| Tồn đọng lớn | bình thường | làm hệ chậm đi | bảng phình, vacuum |
| Hệ sinh thái | Connect, Streams, Debezium | AMQP, MQTT, STOMP | bạn đã có |

Thông lượng là *cỡ độ lớn*, phụ thuộc kích thước tin, nhân bản, phần cứng: đo trên hệ của bạn.

## 4. Real-world Trade-offs
**Tin chậm.** Một việc mất 10 phút: RabbitMQ các việc khác vẫn chảy qua consumer khác (chú ý `consumer_timeout`, mặc định 30 phút). Kafka: mọi tin sau nó trong partition phải chờ, và consumer có thể bị đuổi khỏi group.

**Thêm người đọc.** Kafka: đội phân tích tự tạo group, đọc cả tháng cũ, không ai phải làm gì. RabbitMQ: phải tạo hàng mới và chỉ có tin *từ lúc đó*.

**Vận hành.** Cả hai đều cần người hiểu nó. Kafka: partition, rebalance, đĩa, retention. RabbitMQ: bộ nhớ, tồn đọng, mạng tách. Dịch vụ quản lý sẵn (MSK, Confluent, Amazon MQ, CloudAMQP) thường rẻ hơn một kỹ sư.

**Đúng một lần:** không bên nào cho bạn điều đó khi ghi ra DB. Consumer lũy đẳng ở cả hai ([DIST-10](../distributed-systems/10-delivery-semantics/README.md)).

## 5. Production Scenarios
| Tình huống | Chọn | Vì sao |
| :--- | :--- | :--- |
| `OrderPlaced` cho kho, email, phân tích, tích điểm | A | nhiều nhóm, sẽ còn thêm |
| CDC từ DB cũ | A | Debezium; cần thứ tự và phát lại |
| Tạo thumbnail, xuất PDF | B hoặc C | việc dài ngắn khác nhau, thử lại từng cái |
| Gửi OTP trước tiếp thị | B (hai hàng) | ưu tiên; Kafka thì hai topic |
| Clickstream 200 MB/s | A | thông lượng |
| Nhắc sau 24 giờ | C | `run_at`; dễ xem, dễ hủy |
| 300 việc/phút, đội 4 người | C | không thêm hệ thống |
| Thiết bị IoT nói MQTT | B, hoặc broker MQTT → Kafka | giao thức |

## 6. Common Mistakes
1. Kafka làm hàng đợi công việc rồi tự viết lại ack từng tin, ưu tiên, trễ.
2. RabbitMQ làm kho sự kiện, để hàng tồn vài triệu tin.
3. "Kafka vì sau này sẽ lớn", trong khi hiện tại 50 tin/phút.
4. RabbitMQ classic mirrored queue: đã bị bỏ ở 4.0; dùng quorum queue.
5. `prefetch` không giới hạn: một consumer ôm hết tin, các consumer khác rảnh.
6. Tin rằng RabbitMQ giữ thứ tự khi có 5 consumer.

## 7. Final Decision Rule
```text
1. Dưới vài trăm việc/giây, một ứng dụng, đã có PostgreSQL?      → C.
2. Cần đọc lại quá khứ, hoặc ≥ 2 nhóm độc lập đọc cùng sự kiện?  → A.
3. Cần CDC, xử lý luồng, hoặc > 50.000 tin/s?                    → A.
4. Việc rời rạc, thời gian khác nhau nhiều, ưu tiên/trễ/định tuyến? → B.
5. Còn phân vân: "tin này là SỰ KIỆN đã xảy ra hay VIỆC phải làm?"  sự kiện → A, việc → B/C.
```
Có cả hai nhu cầu thì dùng cả hai được, nhưng tính công vận hành hai hệ; nhiều đội dùng Kafka cho sự kiện và bảng PostgreSQL cho việc.

## 8. Lesson Learned
Chọn theo *cách tin được tiêu thụ*, không theo thông lượng. Đa số hệ không bao giờ chạm giới hạn thông lượng của bên nào.

**Tự kiểm tra:** lấy ba luồng bất đồng bộ trong hệ của bạn. Mỗi cái là sự kiện hay công việc? Công cụ đang dùng có khớp không?
