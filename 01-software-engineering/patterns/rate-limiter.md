---
id: PAT-20
title: "Rate Limiter"
domain: 01-software-engineering/patterns
phase: Y1Q3
kind: pattern
status: draft
prerequisites: []
related_lessons: [SD-03]
related_existing: []
last_updated: 2026-12-24
---

# PAT-20 · Rate Limiter

> **Định nghĩa 1 câu:** Giới hạn số request mỗi client được thực hiện trong một khoảng thời gian, phần vượt bị từ chối hoặc trì hoãn.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Pattern card |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Patterns |
| **Bài học liên quan** | [SD-03](../system-design/rate-limiter.md) |

**Phạm vi bắt buộc**
- thuật toán
- vị trí đặt (gateway/service)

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
Một đối tác viết nhầm vòng lặp, gửi 5.000 req/s. API chịu được 3.000. Mọi khách khác chết theo lỗi của một người.

## 2. Cách hoạt động
| Thuật toán | Ý tưởng | Ưu | Nhược |
| :--- | :--- | :--- | :--- |
| **Token bucket** | xô chứa tối đa `b` token, nạp `r` token/s, mỗi request lấy một | cho phép bùng phát có kiểm soát | hai tham số phải giải thích cho khách |
| Leaky bucket | hàng đợi thoát ra với tốc độ cố định | đầu ra phẳng | thêm độ trễ |
| Fixed window | đếm trong từng phút | rất đơn giản | ở ranh giới hai phút lọt gấp đôi |
| Sliding log | lưu thời điểm từng request | chính xác | tốn bộ nhớ theo số request |
| **Sliding counter** | ước lượng từ hai cửa sổ liền nhau | gần đúng, rẻ | sai số nhỏ |

Ví dụ ranh giới: giới hạn 100/phút, gửi 100 request lúc 10:00:59 và 100 lúc 10:01:00. Fixed window cho qua cả 200 trong một giây.

```mermaid
flowchart LR
    C[Client] --> G["Gateway:<br/>theo IP / API key"] --> S["Service:<br/>theo user + thao tác"] --> D[(DB)]
```
**Đặt ở đâu?** Gateway chặn rẻ và sớm, nhưng không biết nghiệp vụ. Service biết "5 lần thử OTP mỗi tài khoản". Thường cần cả hai.

## 3. Khi nào dùng
API công khai, đăng nhập/OTP (chống dò), lời gọi *đi ra* tới đối tác có hạn mức, công bằng giữa các khách thuê.

## 4. Khi nào KHÔNG dùng
Để chống quá tải nói chung: giới hạn theo khách không ngăn được 10.000 khách cùng đến. Cần thêm giới hạn đồng thời ([Bulkhead](./bulkhead.md)) và load shedding.

## 5. Triển khai tham khảo
Token bucket, không cần job nạp token, tính lười lúc có request:
```java
synchronized boolean tryAcquire() {
    long now = System.nanoTime();
    tokens = Math.min(capacity, tokens + (now - last) * ratePerNano);
    last = now;
    if (tokens < 1) return false;
    tokens -= 1;
    return true;
}
```
Nhiều instance: đưa cùng phép tính vào Lua trên Redis, vì đọc–tính–ghi phải nguyên tử. Redis chết thì sao? **Fail open** (cho qua) với API thường, **fail closed** với đăng nhập/OTP.

Trả lời: `429 Too Many Requests` + `Retry-After`. Có thể thêm số lượt còn lại trong header để client tự điều chỉnh.

**Khóa theo gì:** API key/user tốt hơn IP. Cả một công ty hay nhà mạng có thể chung một IP. Phía sau proxy phải lấy IP thật từ header do *proxy của mình* đặt.

## 6. Trade-offs
| Được | Mất |
| :--- | :--- |
| bảo vệ hệ thống, công bằng | khách thật có thể bị chặn lúc bùng phát |
| chi phí dự đoán được | thêm một vòng Redis mỗi request |

## 7. Ví dụ thực tế
[Stripe — Scaling your API with rate limiters](https://stripe.com/blog/rate-limiters): dùng nhiều lớp, gồm giới hạn theo tốc độ, theo số đồng thời và load shedding.

## 8. Kết hợp với pattern khác
[Retry](./retry-exponential-backoff.md) phía client phải tôn trọng `Retry-After`.

## 9. Checklist áp dụng
- [ ] Giới hạn đặt theo số đo, chạy chế độ *chỉ ghi log* trước khi chặn thật
- [ ] Trả 429 kèm `Retry-After`
- [ ] Đã quyết định hành vi khi Redis chết
- [ ] Metric số lần chặn theo khách

## 10. Tham khảo
Thiết kế đầy đủ, có Lua: [SD-03](../system-design/rate-limiter.md) · [ARCH-09 §3.5](../backend-architecture/09-circuit-breaker-bulkhead/README.md)
