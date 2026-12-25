---
id: PAT-10
title: "Fan-out on Write vs on Read"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [SD-06]
related_existing: []
last_updated: 2026-12-24
---

# PAT-10 · Fan-out on Write vs on Read

> **Định nghĩa 1 câu:** Khi một nội dung cần đến nhiều người, chọn giữa sao chép nó cho từng người lúc *ghi* (push) hoặc gom lại lúc *đọc* (pull).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [SD-06](../system-design/news-feed.md) |

**Phạm vi bắt buộc**
- push vs pull timeline
- hybrid

**Tài liệu gốc gợi ý**
- microservices.io
- Release It!
- Enterprise Integration Patterns
- AWS Builders' Library

**Gói đầu ra**
- [x] Toàn bộ file này theo [pattern-template](../../docs/templates/pattern-template.md) — 1–3 trang, link sang bài học sâu nếu có

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề nó giải quyết
Bảng tin: mỗi người theo dõi 200 người, mở app 10 lần/ngày, đăng 0,1 bài/ngày. Lúc mở app, gom bài mới nhất của 200 người rồi sắp xếp là việc đắt và lặp lại.

## 2. Cách hoạt động
```mermaid
flowchart TB
    subgraph Push["Fan-out on write"]
      P1[A đăng bài] --> P2["chép id vào timeline<br/>của từng follower"]
      P3[B mở app] --> P4["đọc 1 danh sách có sẵn"]
    end
    subgraph Pull["Fan-out on read"]
      Q1[A đăng bài] --> Q2["ghi 1 lần"]
      Q3[B mở app] --> Q4["hỏi 200 người B theo dõi, trộn"]
    end
```
| | Push | Pull |
| :--- | :--- | :--- |
| Chi phí ghi | số follower | 1 |
| Chi phí đọc | 1 | số người đang theo dõi |
| Người có 10 triệu follower đăng bài | 10 triệu lần ghi | 1 lần |
| Tài khoản bỏ hoang | vẫn tốn | không tốn |
| Xóa bài / bỏ theo dõi | phải dọn hoặc lọc lúc đọc | tự đúng |

**Hybrid** (cách phổ biến): push cho người thường; người nổi tiếng thì không push, lúc đọc mới trộn thêm bài của vài người nổi tiếng mà B theo dõi.

## 3. Khi nào dùng
Push khi đọc nhiều hơn ghi rất nhiều và số follower có giới hạn. Pull khi follower lệch lớn, hoặc nội dung ít người đọc lại.

## 4. Khi nào KHÔNG dùng
Quy mô nhỏ: một câu SQL với index `(author_id, created_at)` phục vụ tốt cho hàng chục nghìn người dùng. Đừng dựng hệ thống fan-out trước khi đo.

## 5. Triển khai tham khảo
```java
void onPostCreated(Post post) {
    if (followers.count(post.authorId()) > CELEBRITY_THRESHOLD) return;      // để lúc đọc trộn
    followers.streamIds(post.authorId(), 1000).forEach(batch -> queue.send(new FanOut(post.id(), batch)));
}
// worker: ZADD timeline:{user} <thời gian> <postId>; ZREMRANGEBYRANK timeline:{user} 0 -801
```
- Lưu **id**, không lưu nội dung: sửa bài không phải sửa triệu bản sao.
- Cắt timeline ở khoảng 800 mục, xem xa hơn thì đọc từ DB.
- Bỏ qua người không hoạt động 30 ngày; dựng lại khi họ quay lại.
- Worker phải lũy đẳng: `ZADD` cùng id hai lần không sao.

## 6. Trade-offs
Push đổi *dung lượng và độ trễ lan truyền* lấy *đọc nhanh*. Pull đổi *độ trễ đọc* lấy *đơn giản và luôn đúng*.

## 7. Ví dụ thực tế
Twitter từng mô tả cách kết hợp này cho timeline (được phân tích lại trong DDIA, chương 1).

## 8. Kết hợp với pattern khác
[Competing Consumers](./competing-consumers.md) cho worker; [CQRS](./cqrs.md): timeline là một view đọc.

## 9. Checklist áp dụng
- [ ] Biết phân phối follower, không chỉ trung bình
- [ ] Đo thời gian từ đăng tới khi follower cuối thấy
- [ ] Có ngưỡng người nổi tiếng, chỉnh được

## 10. Tham khảo
Thiết kế đầy đủ: [SD-06](../system-design/news-feed.md) · DDIA, phần Describing Load
