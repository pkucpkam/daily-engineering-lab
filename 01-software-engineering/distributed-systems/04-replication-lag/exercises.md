# DIST-04 · Bài tập — Replication lag

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Gọi tên
Vi phạm bảo đảm nào? (a) "Tôi đổi mật khẩu, đăng nhập lại báo sai, chờ chút thì được." (b) "Số thông báo lúc 3 lúc 5 lúc 3." (c) "Thấy 'đã giao' mà chưa thấy 'đang giao'." (d) "Bạn tôi đăng ảnh, 2 giây sau tôi mới thấy."

### E2. Primary hay replica?
(a) Danh sách sản phẩm; (b) kiểm tra số dư trước khi rút; (c) báo cáo doanh thu tháng trước; (d) trang "đơn hàng của tôi" ngay sau khi đặt; (e) kiểm tra email đã tồn tại; (f) gợi ý tìm kiếm.

### E3. Cách B thất bại khi nào?
"Đọc primary 3 giây sau khi ghi", cookie. Nêu ba tình huống người dùng vẫn thấy dữ liệu cũ.

### E4. So LSN
`replica1` replay tới `0/5000000`, `replica2` tới `0/4FFFFF0`, phiên cần `0/4FFFFF8`. Đọc được ở đâu? Phiên khác cần `1/10`?

## 🟡 L2 — Apply
### E5. Tái hiện và sửa
Làm [lab/](./lab/README.md).
- [ ] Tỉ lệ vi phạm trước và sau khi sửa, với lag 0, 200 ms, 2 giây.

### E6. Hoàn thiện router
Từ §4.2, thêm: loại replica trễ quá X, giới hạn số đọc lùi về primary, bảo đảm monotonic kể cả khi replica bị loại.
- [ ] Test cho từng yêu cầu, không cần DB.

### E7. Rà soát
Lập danh sách truy vấn đang đọc replica trong một dự án (hoặc Project 1 giả định), gắn nhãn "hiển thị" hay "quyết định".
- [ ] Mỗi "quyết định" có cách sửa.

## 🔴 L3 — Deep
### E8. Đơn hàng ma
```text
Luồng: API tạo đơn (primary) → outbox → Kafka → worker gửi email
Worker: SELECT * FROM orders WHERE id = ? (replica) → không có → log "đơn không tồn tại", COMMIT OFFSET
Bình thường lag 20 ms, Kafka mất ~150 ms: không sao trong 8 tháng
Thứ Hai đầu tháng, 09:00–09:20: 3.100 khách không nhận email xác nhận
Cùng lúc: đội dữ liệu chạy báo cáo tháng trên replica
```
1. Dựng chuỗi nhân quả đầy đủ. 2. Vì sao 8 tháng không lộ? 3. Tìm ≥ 3 lỗi thiết kế. 4. Khắc phục cho 3.100 khách. 5. So ba cách sửa: đọc primary, đưa dữ liệu vào sự kiện, thử lại khi không thấy.
- [ ] Nêu vì sao "commit offset khi không tìm thấy" là lỗi nặng nhất.

## 🏆 Challenge
Cài read-your-writes theo LSN vào một app Spring Boot bằng `TransactionSynchronization` + filter.

---
➡️ Đáp án: [solutions.md](./solutions.md)
