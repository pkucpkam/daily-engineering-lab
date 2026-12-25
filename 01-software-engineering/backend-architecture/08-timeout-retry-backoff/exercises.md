# ARCH-08 · Bài tập — Timeout, Retry, Backoff & Jitter

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Nó treo ở đâu?
Client có connect timeout 2s, read timeout 5s, không có timeout tổng, pool 10 connection với acquire timeout vô hạn. Với mỗi tình huống, lời gọi kết thúc sau bao lâu?
1. Máy đích đã tắt, gói tin bị nuốt.
2. Cổng đóng, server trả RST.
3. Server nhận request rồi không trả gì.
4. Server gửi 1 KB mỗi 3 giây, tổng 200 KB.
5. Cả 10 connection đang bị giữ bởi tình huống 4.

### E2. Retry hay không?
Cho biết có retry không và vì sao: (a) `GET` nhận 503 kèm `Retry-After: 10`; (b) `POST /payments` read timeout; (c) `POST /payments` connection refused; (d) `PUT /profile` nhận 504; (e) `POST /orders` có `Idempotency-Key`, connection reset; (f) nhận 422; (g) nhận 401 vì token hết hạn.

### E3. Phép nhân
Client mobile (tối đa 2 lần gọi) → gateway (3) → order (3) → inventory (4) → DB.
1. DB nhận tối đa mấy lần cho một lần bấm nút?
2. Bình thường DB nhận 500 query/s. Khi DB nghẽn, tải tối đa về lý thuyết là bao nhiêu?
3. Chỉ giữ retry ở inventory, có budget 10%. Tải tối đa?

### E4. Chọn timeout
Lời gọi có p50 = 40 ms, p99 = 250 ms, p99,9 = 700 ms. API của bạn phải trả lời trong 2 giây, 100 req/s, 80 thread dành cho việc này. Chọn timeout, số lần thử, backoff. Chứng minh bằng số rằng không vượt 2 giây và không cạn thread khi đối tác treo.

## 🟡 L2 — Apply

### E5. Viết `Retrier`
**Từng bước:** (1) tách `Sleeper` và `Clock` thành interface để test không phải ngủ thật; (2) test: thành công lần 3; lỗi không retry được thì chỉ gọi 1 lần; hết deadline thì dừng; lỗi ném ra là lỗi gốc; (3) test khoảng chờ nằm trong `[0, cap]`; (4) viết code.
- [ ] Toàn bộ test chạy dưới 1 giây.
- [ ] `InterruptedException` được xử lý đúng (khôi phục cờ ngắt).

### E6. Viết `RetryBudget`
Token bucket: mỗi request gốc nạp `ratio` token, mỗi retry tiêu 1, trần `maxTokens`.
- [ ] Test: 1.000 request gốc đều lỗi, mỗi cái muốn retry 2 lần, ratio 0,1 → số retry ≤ 100 + `maxTokens`.
- [ ] An toàn khi nhiều thread gọi.

<details><summary>💡 Hint</summary>Nhân token với 1.000 để dùng số nguyên trong `AtomicLong`, cập nhật bằng vòng `compareAndSet`.</details>

### E7. Review cấu hình
```yaml
gateway:        { timeout: 3s, retries: 2 }
order-service:  { shipping-client: { connect: 5s, read: 10s, maxAttempts: 3, wait: 1s } }
kafka-listener: { gọi order-service đồng bộ, retry vô hạn, không backoff }
```
`POST /orders` ở order-service gọi shipping trong `@Transactional`. Tìm ≥ 6 vấn đề, sửa cấu hình và viết lại dưới dạng bảng có lý do.

## 🔴 L3 — Deep

### E8. Hồi rồi lại sập
```text
14:00:00  DB của inventory khựng 20 giây do vacuum + checkpoint
14:00:20  DB bình thường trở lại (I/O thấp)
14:00–14:25  inventory CPU 100%, p99 30 s, lỗi 80%
Tải từ người dùng:   400 req/s, không đổi
Tải vào inventory:   400 → 3.400 req/s
Log inventory:       "client disconnected" 70% số request; request cũ nhất trong hàng đợi: 48 s
Client → inventory:  timeout 2 s, 3 lần gọi, wait 100 ms cố định; order-service cũng 3 lần gọi
```
1. Vì sao DB hồi mà hệ thống không hồi? 2. Giải thích con số 3.400. 3. Ý nghĩa của "client disconnected" và 48 giây. 4. Hành động ngay, theo thứ tự. 5. Sửa lâu dài ở client *và* server.
- [ ] Có ít nhất một biện pháp phía server không phụ thuộc client cư xử đúng.

## 🏆 Challenge
Truyền deadline qua 3 service bằng header `X-Request-Deadline` (thời gian còn lại, mili giây). Vì sao gửi *thời gian còn lại* an toàn hơn gửi thời điểm tuyệt đối?

---
➡️ Đáp án: [solutions.md](./solutions.md)
