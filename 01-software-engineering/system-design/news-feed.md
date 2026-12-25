---
id: SD-06
title: "News Feed"
domain: 01-software-engineering/system-design
phase: Y1Q4
kind: design
status: draft
prerequisites: []
related_lessons: [PAT-10]
related_existing: []
last_updated: 2026-12-25
---

# SD-06 · News Feed

> **TL;DR** — Câu hỏi trung tâm: gộp bài viết **lúc đăng** (fan-out on write) hay **lúc đọc** (fan-out on read)?
> - Lúc đăng: đọc cực nhanh, nhưng một người 10 triệu follower đăng bài = 10 triệu lần ghi.
> - Lúc đọc: ghi rẻ, đọc phải gộp hàng trăm nguồn.
> - **Hybrid:** người thường thì đẩy, người nổi tiếng thì kéo, trộn lúc đọc.
> - Timeline là *danh sách id trong Redis*, cắt ở vài trăm mục, mất thì dựng lại được.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | System design |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | System Design |
| **Bài học liên quan** | [PAT-10](../patterns/fan-out-write-vs-read.md) |

**Phạm vi bắt buộc**
- fan-out on write vs read
- hybrid cho celebrity
- ranking
- cache timeline
- pagination

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- User có 10 triệu follower đăng bài thì sao? → §5.2
- Lưu timeline ở đâu? → §5.3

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
Mở app, thấy 20 bài mới nhất của những người mình theo dõi, trong 200 ms. Người dùng mở app 10 lần mỗi khi đăng một bài, nên đường *đọc* quyết định cảm nhận.

## 2. Requirements
**Chức năng:** đăng bài; theo dõi/bỏ theo dõi; xem feed cuộn vô hạn; xếp hạng nhẹ.
**Phi chức năng:** đọc p99 < 200 ms; bài mới tới follower trong 5 giây (người nổi tiếng 30 giây cũng được); mất cache thì chậm, không mất dữ liệu; nhất quán cuối cùng là đủ, *trừ* bài của chính mình phải thấy ngay.
**Không làm:** quảng cáo, kiểm duyệt, bình luận.

## 3. Initial Thinking
| | Tính | Kết quả |
| :--- | :--- | ---: |
| Đọc feed | 50 triệu DAU × 10 lần | 500 triệu/ngày ≈ 5.800 QPS, đỉnh 20.000 |
| Đăng bài | 10% DAU × 1 bài | 5 triệu/ngày ≈ 58/s, đỉnh 200 |
| Fan-out | follower trung bình 200 | 1 tỉ lượt ghi/ngày ≈ **11.600/s**, đỉnh 40.000 |
| Người 10 triệu follower | 1 bài | 10 triệu ghi; ở 100.000/s là 100 giây |
| Timeline | 50 triệu × 500 id × 16 B thô | 400 GB; phần đệm của Redis có thể gấp vài lần |
| Bài viết | 5 triệu × 1 KB × 365 | ~1,8 TB/năm |

Kết luận: trung bình thì đẩy được; *đuôi* của phân bố follower phá mọi thứ. Chỉ giữ timeline cho người hoạt động trong 30 ngày.

## 4. Architecture Design + API
```mermaid
flowchart LR
    A[Đăng bài] --> PS[Post service] --> PD[(Bài viết)]
    PS -->|outbox| K[Kafka] --> F["Fan-out worker"]
    F --> G[(Quan hệ theo dõi)]
    F -->|"người thường: đẩy id"| T[("Timeline cache<br/>Redis")]
    R[Đọc feed] --> FS[Feed service]
    FS --> T
    FS -->|"người nổi tiếng: kéo"| CP[("Bài mới theo tác giả")]
    FS --> H["Bù nội dung + xếp hạng"] --> PC[(Cache bài viết)]
```
```http
POST /v1/posts            Idempotency-Key  → 201
GET  /v1/feed?cursor=…&limit=20 → {items, nextCursor}
PUT/DELETE /v1/following/{userId}
```
```sql
CREATE TABLE follow (follower_id bigint, followee_id bigint, created_at timestamptz, PRIMARY KEY (follower_id, followee_id));
CREATE INDEX ON follow (followee_id, follower_id);     -- "ai theo dõi X?" cho fan-out
CREATE TABLE post (id bigint PRIMARY KEY, author_id bigint, body text, created_at timestamptz, deleted_at timestamptz);   -- id kiểu Snowflake: sắp theo thời gian
```

## 5. Deep Dive

### 5.1 Đẩy hay kéo
| | Đẩy (on write) | Kéo (on read) |
| :--- | :--- | :--- |
| Đọc | 1 lần `ZREVRANGE` | gộp N danh sách |
| Ghi | N follower | 1 |
| Người không hoạt động | phí công ghi | không tốn |
| Bỏ theo dõi, xóa bài | phải lọc lúc đọc | đúng tự nhiên |

### 5.2 User có 10 triệu follower đăng bài thì sao?
**Không đẩy.** Đặt ngưỡng, ví dụ 50.000 follower: vượt thì chỉ ghi vào danh sách "bài mới của tác giả này". Khi đọc: lấy timeline đã đẩy + bài mới của các tác giả lớn mà người này theo dõi (thường < 20) → trộn theo thời gian. 20 danh sách từ Redis, pipelining, vài ms.

Ngưỡng tính thế nào? Chi phí đẩy = số follower *hoạt động*; chi phí kéo = số lượt đọc của follower trong thời gian bài còn mới. Đẩy có lợi khi mỗi bài được đọc nhiều hơn số lần ghi. Bắt đầu bằng một con số, rồi điều chỉnh theo tải fan-out thực tế.

Chi tiết dễ sai:
- Tác giả vượt ngưỡng: bài cũ đã đẩy vẫn ở timeline → **khử trùng theo id** khi trộn.
- Danh sách "bài mới" của người nổi tiếng là **khóa nóng** → cache tại chỗ vài giây.
- Người thường nhưng lớn (40.000 follower): fan-out theo lô 1.000, hàng riêng để không chặn người khác.

Xem [pattern fan-out](../patterns/fan-out-write-vs-read.md).

### 5.3 Lưu timeline ở đâu?
Redis `ZSET` mỗi người: member = postId, score = postId/thời gian; chỉ **id**, không nội dung (sửa bài chỉ sửa một chỗ). Cắt còn 500 mục bằng `ZREMRANGEBYRANK`. TTL 30 ngày kể từ lần đọc cuối.

Đây là **dữ liệu dẫn xuất**. Mất node: dựng lại bằng cách kéo bài gần đây của những người đang theo dõi, từ PostgreSQL. Phải *giới hạn tốc độ* dựng lại: 5 triệu người cùng mất timeline là một [stampede](../backend-architecture/07-cache-stampede-hot-key/README.md).

Cuộn quá 500 bài: chuyển sang kéo từ DB; rất ít người tới đó.

### 5.4 Phân trang
Cursor = `(điểm cuối, id cuối)`, không dùng offset: bài mới chèn vào đầu làm offset lặp bài. Feed có xếp hạng thì điểm đổi theo thời gian: chụp danh sách id của phiên khi mở (200 mục, TTL 10 phút) rồi cuộn trong bản chụp đó.

### 5.5 Xếp hạng
Lấy 300 ứng viên → chấm điểm nhanh (độ mới, mức tương tác, độ thân) → đa dạng hóa (không quá 2 bài liền của một người) → 20. Bắt đầu bằng công thức tay và *thứ tự thời gian* làm đường lui khi dịch vụ xếp hạng chậm.

### 5.6 Xóa bài, bỏ theo dõi, chặn
Không đi xóa 10 triệu timeline. Lọc *lúc đọc*: bù nội dung thấy `deleted_at` thì bỏ; kiểm tra danh sách chặn. Vì vậy lấy dư (30 để hiển thị 20). Chặn là yêu cầu an toàn: kiểm tra với dữ liệu mới, không dùng cache cũ.

## 6. Bottlenecks
1. Fan-out dồn khi có sự kiện lớn: đo **độ trễ fan-out**; ưu tiên follower đang online.
2. Bộ nhớ Redis: cắt 500, chỉ người hoạt động.
3. Bù nội dung: 20 bài = 20 lần đọc → `MGET` một lần.
4. ×10: phân timeline theo `user_id` (tự nhiên, không cần join chéo).

## 7. Failure Handling
| Hỏng | Người dùng thấy | Xử lý |
| :--- | :--- | :--- |
| Fan-out chậm | bài tới trễ | consumer lag alert; bài *của mình* chèn thẳng lúc đọc |
| Redis timeline chết | feed chậm, ngắn | kéo từ DB có giới hạn; "đang tải thêm" |
| Xếp hạng chết | theo thời gian | timeout 100 ms rồi bỏ qua |
| Fan-out chạy lại | không gì | `ZADD` cùng member là lũy đẳng |

## 8. Trade-offs
- Hybrid: tốt nhất cho cả hai đầu, giá là *hai đường code* phải đúng cùng lúc.
- Lọc lúc đọc: xóa bài tức thì, feed thỉnh thoảng thiếu mục.
- Nhất quán cuối cùng: chấp nhận bài tới sau 5 giây.
- **Nhỏ hơn 1 triệu người dùng: kéo từ PostgreSQL với index `(author_id, id DESC)` là đủ.** Đừng bắt đầu bằng hybrid.

## 9. Final Summary
Đẩy cho số đông, kéo cho người nổi tiếng, trộn và lọc lúc đọc. Timeline là cache của id, mất được.

**Tự kiểm tra:** (1) Tính số ghi fan-out/ngày nếu follower trung bình 500 và 30% follower hoạt động. (2) Một người theo dõi 5.000 tài khoản lớn: đường kéo tốn gì, giới hạn ở đâu? (3) Viết câu SQL kéo 20 bài mới nhất từ 200 người đang theo dõi sao cho mỗi người chỉ đọc vài dòng index.
<details><summary>Gợi ý</summary>

(1) 5 triệu × 500 × 0,3 = 750 triệu ≈ 8.700/s. (2) 5.000 danh sách mỗi lần mở: giới hạn 200 tác giả có tương tác gần nhất, phần còn lại cập nhật nền. (3) `SELECT p.* FROM follow f CROSS JOIN LATERAL (SELECT * FROM post WHERE author_id = f.followee_id ORDER BY id DESC LIMIT 20) p WHERE f.follower_id = :me ORDER BY p.id DESC LIMIT 20` với index `(author_id, id DESC)`.
</details>
