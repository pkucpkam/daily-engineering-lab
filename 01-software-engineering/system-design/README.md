# System Design

Các bài thiết kế hệ thống hoàn chỉnh: requirements → estimation → API → data model → kiến trúc → bottleneck → trade-off. Ngân hàng đề luyện thêm: [30 Advanced System Design Challenges](./30%20Advanced%20System%20Design%20Challenges%20(Interview-Level).md) và [8-Week Practice Roadmap](../8-Week%20Engineering%20Practice%20Roadmap.md). Bài đã có: [caching-layered-strategy.md](./caching-layered-strategy.md).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** nhận một đề mơ hồ, hỏi đúng câu, ước lượng bằng số, vẽ kiến trúc vừa đủ và nói thẳng nó yếu ở đâu.

### Bản đồ
```mermaid
flowchart LR
    R["Yêu cầu: hỏi, cắt phạm vi"] --> E["Ước lượng"] --> A["API, model dữ liệu"]
    A --> H["Sơ đồ đơn giản nhất chạy được"] --> B["Nút thắt đầu tiên?"]
    B --> D["Đào sâu 1–2 chỗ"] --> T["Đánh đổi, khi hỏng"]
    B -->|sửa rồi hỏi lại| H
```
Thiết kế hệ thống không phải ghép các hộp Kafka, Redis, Cassandra. Bắt đầu với **một app và một DB**, rồi chỉ thêm hộp khi *con số* bắt phải thêm.

### Số nên thuộc
| Đại lượng | Cỡ |
| :-- | :-- |
| 1 triệu lượt/ngày | khoảng 12/giây; đỉnh lấy gấp 5–10 |
| Đọc RAM, SSD, đi về trong cùng datacenter | ~100 ns, ~100 µs, ~0,5 ms |
| Đi về xuyên lục địa | ~150 ms |
| PostgreSQL một máy tốt | hàng nghìn tới chục nghìn truy vấn đơn giản mỗi giây |
| 99,9% | khoảng 43 phút hỏng mỗi tháng |

Đây là bậc độ lớn để ước lượng. Khi quyết định thật thì phải đo.

### Thứ tự học
1. [SD-01](./framework-estimation.md) → [SD-02](./url-shortener.md) → [SD-03](./rate-limiter.md): khung làm bài và hai đề nhỏ.
2. [SD-05](./ticket-booking.md) → [SD-07](./payment-system.md): tính đúng đắn dưới tranh chấp, sát với Project 1 nhất.
3. [SD-04](./notification-system.md) → [SD-06](./news-feed.md): phát tán số lượng lớn.
4. Khi cần: [SD-08](./chat-system.md) (kết nối giữ lâu), [SD-09](./ledger-system.md) (tiền và tài khoản nóng, học sau SD-07), [SD-10](./multi-region-system.md) (nhiều region, học sau DIST-06 và AWS-09).
5. Luyện: mỗi tháng một đề trong [30 Advanced System Design Challenges](<./30 Advanced System Design Challenges (Interview-Level).md>).

### Tự luyện một đề (60 phút)
Tự làm 45 phút trên giấy, **nói thành tiếng** → so với bài mẫu 10 phút → viết 3 điều bỏ sót. Hai tuần sau làm lại đúng đề đó.

### Kiểm tra cả chủ đề
<details><summary>Khi nào thêm cache, read replica, sharding? Theo thứ tự nào?</summary>

Sửa query và index → tăng máy → cache cho dữ liệu đọc nhiều, chịu cũ được → replica khi *đọc* là nút thắt → sharding khi *ghi* hoặc dung lượng vượt một máy. Mỗi bước tốn hơn và khó quay lại hơn bước trước.
</details>
<details><summary>Người phỏng vấn nói "hệ này cần nhất quán mạnh". Hỏi lại gì?</summary>

"Với dữ liệu nào?" Số dư thì cần, số lượt thích thì không. Phần lớn hệ chỉ có một góc nhỏ cần mạnh; tách góc đó ra là phần hay nhất của thiết kế.
</details>

**Bẫy khi học:** học thuộc đáp án. Đổi một con số trong đề (gấp 100 lần) và xem chỗ nào vỡ trước.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **System design** · Template: [system-design-template.md](templates/system-design-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| SD-01 | [Framework & Back-of-envelope estimation](framework-estimation.md) | Năm 1 · Q4 | ✍️ |
| SD-02 | [URL Shortener](url-shortener.md) | Năm 1 · Q4 | ✍️ |
| SD-03 | [Rate Limiter](rate-limiter.md) | Năm 1 · Q4 | ✍️ |
| SD-04 | [Notification System](notification-system.md) | Năm 1 · Q4 | ✍️ |
| SD-05 | [Ticket Booking](ticket-booking.md) | Năm 1 · Q4 | ✍️ |
| SD-06 | [News Feed](news-feed.md) | Năm 1 · Q4 | ✍️ |
| SD-07 | [Payment System](payment-system.md) | Năm 1 · Q4 | ✍️ |
| SD-08 | [Hệ thống chat realtime](chat-system.md) | Năm 1 · Q4 | ✍️ |
| SD-09 | [Sổ cái kế toán kép (ledger)](ledger-system.md) | Năm 1 · Q4 | ✍️ |
| SD-10 | [Hệ thống nhiều region: dự phòng thảm họa và active-active](multi-region-system.md) | Năm 3 · Q2 | ✍️ |

**Tài liệu gốc của chủ đề:** System Design Interview (Alex Xu) vol 1-2 · DDIA · ByteByteGo · High Scalability blog

<!-- CURRICULUM:END -->
