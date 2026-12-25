# SEC-06 · Bài tập — Threat modeling

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Chữ nào?
(a) sửa `price` trong request; (b) nhân viên nói "tôi không xóa đơn đó"; (c) `/invoices/1002` của người khác; (d) upload file 10 GB; (e) đặt `role=admin` trong JWT không kiểm chữ ký; (f) server giả DNS của đối tác.

### E2. Ranh giới
Vẽ DFD cho "quên mật khẩu qua email". Có bao nhiêu ranh giới? Kho nào chứa thứ nhạy cảm?

### E3. Cần làm không?
(a) đổi thư viện biểu đồ; (b) cho đối tác tải báo cáo qua link; (c) thêm cột `note` cho đơn; (d) cho chatbot xem đơn hàng.

### E4. Bốn cách
Với rủi ro "lưu CCCD của khách": viết một phương án cho mỗi cách xử lý.

## 🟡 L2 — Apply
### E5. Project 1
Làm [lab/](./lab/README.md).
- [ ] Một trang; ≥ 8 mối đe dọa; 3 thành ticket có tiêu chí xong.

### E6. Quên mật khẩu
STRIDE cho luồng ở E2.
- [ ] Có: dò tài khoản, token dùng lại, host header, dồn email.

### E7. Biến thành test
Viết test tự động cho 3 mối đe dọa của webhook.
- [ ] Sai chữ ký, phát lại, sai số tiền.

## 🔴 L3 — Deep
### E8. Lỗ hổng không nằm trong mã
```text
Chương trình giới thiệu: người mới nhập mã → cả hai nhận 50.000đ vào ví. Ví dùng để mua thẻ cào.
Tuần đầu: 9.200 tài khoản mới, 87% từ 14 thiết bị; thiệt hại 460 triệu
Pentest trước ra mắt: đạt, không có lỗ hổng nghiêm trọng
```
1. Vì sao pentest không thấy? 2. Vẽ attack tree cho "rút tiền từ giới thiệu". 3. Chọn 4 biện pháp ở các tầng khác nhau, kèm ảnh hưởng tới người dùng thật. 4. Câu hỏi nào trong buổi 60 phút đã phát hiện ra nó, và ai là người hỏi?
- [ ] Có một biện pháp *nghiệp vụ*, không phải kỹ thuật.

## 🏆 Challenge
Threat model cho chính pipeline CI/CD của bạn: tài sản là "quyền đưa mã lên production".

---
➡️ Đáp án: [solutions.md](./solutions.md)
