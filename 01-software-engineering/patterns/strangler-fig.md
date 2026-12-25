---
id: PAT-19
title: "Strangler Fig"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [CQ-05]
related_existing: []
last_updated: 2026-12-24
---

# PAT-19 · Strangler Fig

> **Định nghĩa 1 câu:** Thay hệ thống cũ từng phần: đặt một lớp định tuyến phía trước, chuyển dần từng chức năng sang hệ mới, tới khi hệ cũ không còn gì để làm.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [CQ-05](../code-quality/05-seams-strangler/README.md) |

**Phạm vi bắt buộc**
- routing dần
- anti-corruption layer
- legacy modernization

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
Hệ Java 7 / JBoss chạy 12 năm, 400 màn hình. Viết lại từ đầu mất 2 năm, trong lúc đó hệ cũ vẫn thay đổi, và ngày chuyển là một canh bạc duy nhất.

## 2. Cách hoạt động
```mermaid
flowchart LR
    U[Người dùng] --> F[Lớp định tuyến]
    F -->|"/reports, /products"| N[Hệ mới]
    F -->|còn lại| O[Hệ cũ]
    N <-->|"anti-corruption layer"| O
```
Chu trình cho mỗi chức năng: **chọn → dựng ở hệ mới → chạy song song so kết quả → chuyển 1%, 10%, 100% → xóa ở hệ cũ**.

**Anti-corruption layer (ACL):** lớp dịch giữa hai cách mô hình. Hệ cũ gọi trạng thái đơn là `'03'`, hệ mới gọi `SHIPPED`. ACL giữ cho `'03'` không lọt vào code mới.

## 3. Khi nào dùng
Hệ cũ lớn, vẫn đang kiếm tiền, không được phép dừng; và chặn được request để định tuyến.

## 4. Khi nào KHÔNG dùng
- Hệ nhỏ: viết lại trong vài tuần rẻ hơn dựng định tuyến và đồng bộ dữ liệu.
- Không có cam kết đi hết: dừng giữa chừng là phải nuôi **hai** hệ thống.

## 5. Triển khai tham khảo
```nginx
location /reports/ { proxy_pass http://new-app; }
location /         { proxy_pass http://legacy;  }
```
**Chọn lát đầu tiên:** đủ nhỏ để xong trong vài tuần, có giá trị thấy được, ít phụ thuộc, *chỉ đọc* nếu có thể. Báo cáo thường là ứng viên tốt.

**Dữ liệu là phần khó:**

| Giai đoạn | Ai ghi | Hệ kia đọc thế nào |
| :--- | :--- | :--- |
| 1 | hệ cũ | hệ mới đọc qua view/API |
| 2 | hệ cũ | CDC đẩy sang DB mới |
| 3 | hệ **mới** | đồng bộ ngược về hệ cũ |
| 4 | hệ mới | hệ cũ không còn dùng |

Quy tắc: mỗi dữ liệu có đúng **một** nơi ghi tại một thời điểm. Hai nơi cùng ghi là bài toán xung đột bạn không muốn giải.

**Chạy song song:** gửi cùng request cho cả hai, trả kết quả của hệ cũ, ghi lại chỗ khác. Chỗ khác thường là *bug của hệ cũ mà người dùng đã quen*: hỏi nghiệp vụ trước khi "sửa". Chỉ làm với thao tác đọc.

**Phiên đăng nhập:** hai hệ phải dùng chung SSO hoặc token ngay từ đầu.

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| rủi ro chia nhỏ, quay lại bằng một dòng cấu hình | chạy và vận hành hai hệ trong thời gian dài |
| có giá trị sớm | tốn công cho lớp đồng bộ rồi sẽ bỏ |

## 7. Ví dụ thực tế
Tên gọi và ý tưởng: [Fowler — Strangler Fig Application](https://martinfowler.com/bliki/StranglerFigApplication.html).

## 8. Kết hợp với pattern khác
[Outbox](./outbox.md)/CDC để đồng bộ; feature flag để chuyển theo phần trăm; [Fallback](./fallback-graceful-degradation.md) về hệ cũ khi hệ mới lỗi.

## 9. Checklist áp dụng
- [ ] Lớp định tuyến có trước chức năng đầu tiên
- [ ] Mỗi lát có điều kiện quay lại
- [ ] **Xóa code cũ** là một phần của "xong"
- [ ] Theo dõi phần trăm lưu lượng còn ở hệ cũ

## 10. Tham khảo
Bài sâu: [CQ-05](../code-quality/05-seams-strangler/README.md) · Sam Newman, *Monolith to Microservices*
