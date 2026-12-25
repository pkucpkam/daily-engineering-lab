# AWS-05 · Bài tập — S3

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Tính tiền
2 triệu ảnh × 400 KB, ít được xem sau 60 ngày. So Standard với Standard-IA mỗi tháng (chưa tính phí đọc). Làm lại với 100 triệu file 8 KB.

### E2. Presigned hay không?
Ảnh sản phẩm trang chủ; hóa đơn PDF của một khách; video 4 GB khách tải lên; app đọc file cấu hình; đối tác lấy báo cáo mỗi ngày.

### E3. Vì sao URL hỏng?
(a) Ký hạn 7 ngày, chết sau 6 giờ. (b) `SignatureDoesNotMatch` chỉ khi gọi từ trình duyệt. (c) `AccessDenied` dù chữ ký đúng.

### E4. Tìm lỗi
Client gửi tên file, app ký `PUT uploads/{filename}`, hạn 24 giờ, không kiểm tra loại; bucket public để hiển thị ảnh; Lambda tạo thumbnail ghi vào `uploads/thumb/`.

## 🟡 L2 — Apply
### E5. Luồng upload
Làm [lab/](./lab/README.md).
- [ ] Upload thành công và 4 cách dùng sai đều bị từ chối.

### E6. Dọn bucket
Viết lifecycle cho: `logs/` (30 ngày nóng, giữ 1 năm), `uploads/tmp/` (1 ngày), versioning bật, multipart.
- [ ] Ước tính tiền trước/sau với 5 TB log, tăng 200 GB/tháng.

### E7. File lớn
Upload 1 GB bằng multipart presigned từ client; ngắt mạng ở 60% rồi tiếp tục.
- [ ] Chỉ gửi lại phần thiếu.

## 🔴 L3 — Deep
### E8. Hóa đơn S3 gấp 6
```text
Tháng 5: $410. Tháng 6: $2.460
Standard, object hiện tại:   6 TB  (không đổi)
Noncurrent versions:        61 TB  (tháng 5: 7 TB)
Incomplete multipart:        3 TB
PUT requests:              190 triệu (tháng 5: 4 triệu)
Deploy 28/5: job "đồng bộ trạng thái" ghi lại 65.000 file JSON (300 KB) mỗi 15 phút, kể cả khi không đổi
```
1. Kiểm chứng số PUT từ mô tả job. 2. Giải thích con số noncurrent. 3. Ước tính từng phần của phần tăng. 4. Sửa ngay và sửa gốc. 5. Vì sao không ai biết suốt một tháng?
- [ ] Phép nhân khớp với 190 triệu trong khoảng ±5%.

## 🏆 Challenge
CloudFront + OAC cho ảnh, tự tạo kích thước theo yêu cầu, bucket hoàn toàn private.

---
➡️ Đáp án: [solutions.md](./solutions.md)
