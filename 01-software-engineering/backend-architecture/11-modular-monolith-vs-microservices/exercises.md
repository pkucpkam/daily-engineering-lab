# ARCH-11 · Bài tập — Modular monolith vs Microservices

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đặt vào ma trận
Xếp vào một trong bốn góc §2: (a) 12 service, chung một PostgreSQL, deploy cùng đêm thứ Tư; (b) một JAR, 6 module, test Modulith xanh, mỗi module một schema; (c) một WAR, mọi class import mọi class; (d) service thanh toán riêng, DB riêng, một đội riêng, deploy lúc nào cũng được.

### E2. Tính giá của việc tách
Trang đơn hàng hiện là một query JOIN 8 ms. Tách ra 5 service, gọi *tuần tự*, mỗi lời gọi 6 ms, sẵn sàng 99,95%. Tính độ trễ và độ sẵn sàng. Gọi song song thì sao? Còn thiếu gì trong phép tính?

### E3. Lý do hợp lệ?
Hợp lệ hay không, cần thêm số liệu gì: (a) "code rối quá, tách ra cho sạch"; (b) "module sinh PDF làm hết heap mỗi cuối tháng"; (c) "đội mobile muốn dùng Node.js"; (d) "đội khuyến mãi chờ trung bình 6 ngày để được deploy"; (e) "để sau này scale".

### E4. Tìm ranh giới
Hệ thống phòng khám: đặt lịch, hồ sơ bệnh án, kê đơn, kho thuốc, thanh toán, nhắc lịch SMS. Đề xuất module; với mỗi module ghi bảng nó sở hữu, API, sự kiện phát ra. "Bệnh nhân" nghĩa là gì ở mỗi module?

## 🟡 L2 — Apply
### E5. Dựng và phá ranh giới
Làm [lab/](./lab/README.md) phần 1–3.
- [ ] Cố ý gây ba loại vi phạm: truy cập `internal`, vòng phụ thuộc, dùng repository của module khác. Lưu lại thông báo của từng loại.

### E6. Gỡ vòng phụ thuộc
`order` gọi `inventory.reserve()`; `inventory` gọi `order.isCancelled()` để nhả hàng. Gỡ vòng bằng hai cách khác nhau và so sánh.
- [ ] Một cách dùng sự kiện, một cách không.

### E7. Kế hoạch cắt dữ liệu
Bảng `customer` được 4 module ghi: `sales` (tên, sđt), `loyalty` (điểm, hạng), `billing` (mã số thuế, địa chỉ hóa đơn), `support` (ghi chú). Viết kế hoạch cắt thành 4 bảng, không downtime, từng bước deploy được và *quay lại được*.
- [ ] Mỗi bước ghi: thay đổi gì, kiểm tra gì trước khi đi tiếp, quay lại thế nào.

<details><summary>💡 Hint</summary>Expand → migrate → contract: tạo bảng mới, ghi cả hai nơi, chép dữ liệu cũ, so khớp, chuyển đọc, bỏ ghi cũ.</details>

## 🔴 L3 — Deep
### E8. Tư vấn cho công ty B
```text
7 lập trình viên · 23 service · 1 PostgreSQL dùng chung · Kubernetes tự quản
30 yêu cầu gần nhất: trung bình 4,2 repo mỗi yêu cầu; 19/30 phải deploy theo thứ tự
order, order-item, order-status: 96% số commit đổi cùng nhau
Đặt hàng: 14 lời gọi HTTP đồng bộ, p99 = 2,8 s
Sự cố quý này: 11, trong đó 7 do "service X chưa lên version mới"
Tải đỉnh: 60 req/s
Service image-resize: CPU cao, deploy 2 lần/năm, không đụng DB chung
```
1. Đây là góc nào của ma trận? Bằng chứng. 2. Tải có biện minh cho kiến trúc này không? 3. Đề xuất kiến trúc đích: còn bao nhiêu đơn vị triển khai, là gì, vì sao. 4. Lộ trình 3 tháng, việc nào trước. 5. Viết ADR và dự đoán ba phản đối cùng câu trả lời.
- [ ] Có ít nhất một service được *giữ riêng*, kèm lý do.

## 🏆 Challenge
Đưa Spring Modulith vào Project 1 và sinh sơ đồ module bằng `Documenter`.

---
➡️ Đáp án: [solutions.md](./solutions.md)
