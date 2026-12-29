# ARCH-15 · Bài tập — Tích hợp hệ thống ngoài: webhook, API đối tác, trao đổi file

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Kết quả nào?
Lời gọi chuyển tiền nhận: (a) `ConnectException: Connection refused`; (b) `HttpTimeoutException` sau 30 giây; (c) HTTP 422 "tài khoản không tồn tại"; (d) HTTP 502; (e) HTTP 200 với body `{"code":"77"}` mà tài liệu không có mã 77. Mỗi cái ghi trạng thái gì, có gửi lại không?

### E2. Sắp thứ tự
Sắp lại: gọi đối tác · commit · sinh mã giao dịch · lưu dòng `CREATED` · cập nhật kết quả. Chuyện gì xảy ra nếu gọi đối tác trước khi commit?

### E3. Trả mã gì?
Webhook: (a) hợp lệ, mới; (b) hợp lệ, trùng; (c) sai chữ ký; (d) hợp lệ nhưng DB của bạn đang chết; (e) loại sự kiện bạn không quan tâm.

### E4. Tìm lỗ hổng
Chữ ký là `HMAC(secret, body)`; `timestamp` và `event-id` nằm trong header, không được ký. Kẻ gian bắt được một request thật. Kể hai việc họ làm được.

## 🟡 L2 — Apply

### E5. Chạy lab
Làm [lab/](./lab/README.md).
- [ ] Ghi dự đoán `moneyMoved` cho ba kịch bản trước khi chạy.
- [ ] Đổi `MessageDigest.isEqual` thành `equals`: test nào đỏ? Vì sao điều đó đáng lo?

### E6. Xoay khóa
Sửa `WebhookReceiver` để chấp nhận hai secret trong thời gian chuyển đổi.
- [ ] Test: ký bằng khóa cũ và khóa mới đều được; sau khi bỏ khóa cũ thì khóa cũ bị từ chối.

<details><summary>💡 Hint</summary>Nhận `List<byte[]>`. Kiểm hết danh sách rồi mới kết luận.</details>

### E7. Đọc file an toàn
Viết hàm đọc CSV có dòng cuối `TOTAL;<số dòng>;<tổng tiền>`. Trả về danh sách giao dịch hoặc từ chối cả file.
- [ ] Test: file đủ; thiếu dòng tổng (bị cắt); tổng tiền lệch 1 đồng; file trống; cùng file xử lý lần hai.

<details><summary>💡 Hint</summary>Dòng tổng thiếu là dấu hiệu file bị cắt. Đừng cộng dồn vào DB trước khi kiểm xong.</details>

## 🔴 L3 — Deep

### E8. 1.204 giao dịch "thất bại"
```text
14:00–14:25  đối tác chậm: p99 từ 800 ms lên 45 s. Client timeout 10 s.
Log của ta:  1.204 giao dịch → status=FAILED (HttpTimeoutException)
Người dùng bấm "Thử lại": 631 lần, mỗi lần mã giao dịch mới → 615 thành công
Webhook "transfer.succeeded" 14:05–15:10: 1.189 sự kiện → log: "order already FAILED, ignored"
15:30  tổng đài: 40 cuộc gọi "bị trừ tiền hai lần"
Retry của client: 3 lần, backoff 1 s, cùng mã giao dịch
```
1. Ước lượng số khách bị trừ hai lần. Con số nào chắc, con số nào phải đợi đối soát?
2. Chỉ ra ba lỗi thiết kế, theo thứ tự gây hại.
3. Retry 3 lần có làm tăng số lần trừ tiền không? Nó gây hại gì khác?
4. Viết các bước xử lý trong 2 giờ tới, gồm cả điều nói với khách.
5. Sửa thiết kế: trạng thái, chữ trên màn hình khi chưa biết kết quả, xử lý webhook.
- [ ] Câu 4 không hoàn tiền cho ai trước khi có bằng chứng, và nêu bằng chứng đó là gì.

## 🏆 Challenge
**Gắn với:** Project 1. Viết một cổng thanh toán giả lập có thể bật lỗi: chậm, trả 502 sau khi đã trừ tiền, gửi webhook trùng và sai thứ tự. Chạy 10.000 đơn và chứng minh đối soát bằng 0.

---
➡️ Đáp án: [solutions.md](./solutions.md)
