---
id: PAT-05
title: "Fallback & Graceful Degradation"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [ARCH-09]
related_existing: []
last_updated: 2026-12-24
---

# PAT-05 · Fallback & Graceful Degradation

> **Định nghĩa 1 câu:** Khi một phần hệ thống hỏng hoặc quá tải, chủ động phục vụ ít hơn nhưng vẫn đúng, thay vì hỏng toàn bộ.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [ARCH-09](../backend-architecture/09-circuit-breaker-bulkhead/README.md) |

**Phạm vi bắt buộc**
- static fallback, cache fallback, feature shedding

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
Trang sản phẩm ghép từ 6 nguồn. Mỗi nguồn sẵn sàng 99,9%. Đòi đủ cả 6 thì trang chỉ đạt khoảng 99,4%. Nếu chỉ 2 nguồn là bắt buộc thì đạt khoảng 99,8%.

## 2. Cách hoạt động
Phân loại trước, lúc bình tĩnh:

```mermaid
flowchart TB
    F{"Thiếu phần này,<br/>trang còn đúng không?"}
    F -->|Còn đúng| H[Ẩn phần đó]
    F -->|"Cũ một chút vẫn được"| C["Dùng bản cache cũ,<br/>ghi rõ thời điểm"]
    F -->|"Có giá trị chung hợp lý"| S[Giá trị tĩnh]
    F -->|"Làm sau cũng được"| Q[Ghi nhận vào hàng đợi]
    F -->|Không| E["Báo lỗi rõ ràng,<br/>nói khi nào thử lại"]
```

| Kiểu | Ví dụ | Rủi ro |
| :--- | :--- | :--- |
| Static fallback | danh sách bán chạy chung thay cho gợi ý cá nhân | nội dung cũ không ai cập nhật |
| Cache fallback | tỉ giá 5 phút trước | cũ quá mức cho phép: cần giới hạn tuổi |
| Feature shedding | tắt tìm kiếm nâng cao khi CPU > 85% | cần cờ tắt có sẵn, đã thử |
| Load shedding | từ chối sớm request ưu tiên thấp | phải phân được ưu tiên |

## 3. Khi nào dùng
Tính năng phụ trợ, dữ liệu chịu được độ cũ, hệ thống có đỉnh tải lớn.

## 4. Khi nào KHÔNG dùng
- Số dư, tồn kho lúc đặt, kết quả chống gian lận: đoán sai tệ hơn báo lỗi.
- Fallback gọi sang nơi yếu hơn (cache chết → dồn hết vào DB).
- Fallback phức tạp hơn đường chính: thêm một hệ thống ít được kiểm tra.

## 5. Triển khai tham khảo
```java
CompletableFuture<List<Item>> related = supplyAsync(() -> recommend(id), pool)
        .orTimeout(200, MILLISECONDS)
        .exceptionally(e -> { fallbackCounter.increment(); return List.of(); }); // luôn đếm
```
Kèm **kill switch**: cờ tắt từng tính năng, đổi được mà không cần deploy ([CICD-08](../../02-devops-and-cloud/ci-cd-pipelines/08-feature-flags/README.md)).

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| luồng chính sống sót | nhiều trạng thái giao diện phải thiết kế |
| đội có thêm thời gian sửa | lỗi bị che nếu không có metric |

## 7. Ví dụ thực tế
AWS lập luận nên *tránh* fallback phức tạp trong hệ phân tán, ưu tiên làm đường chính bền hơn: [Avoiding fallback in distributed systems](https://aws.amazon.com/builders-library/avoiding-fallback-in-distributed-systems/). Nên đọc như một góc nhìn phản biện.

## 8. Kết hợp với pattern khác
[Circuit Breaker](./circuit-breaker.md) và [Bulkhead](./bulkhead.md) kích hoạt fallback; [Cache-Aside](./cache-aside.md) cung cấp bản cũ.

## 9. Checklist áp dụng
- [ ] Bảng "bắt buộc / có thể thiếu" cho từng màn hình, nghiệp vụ đã duyệt
- [ ] Người dùng thấy *ít hơn*, không thấy *sai*
- [ ] Đếm và alert tỉ lệ phục vụ bằng fallback
- [ ] Fallback được chạy thử định kỳ

## 10. Tham khảo
Bài sâu: [ARCH-09 §3.6](../backend-architecture/09-circuit-breaker-bulkhead/README.md) · Google SRE Book — [Handling Overload](https://sre.google/sre-book/handling-overload/)
