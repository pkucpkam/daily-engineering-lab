# ARCH-11 · Đáp án — Modular monolith vs Microservices

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Distributed monolith. (b) Modular monolith. (c) Big ball of mud. (d) Microservice đúng nghĩa.
</details>

### E2
<details><summary>Xem đáp án</summary>

Tuần tự: `5 × 6 = 30 ms`, gần gấp 4. Sẵn sàng: `0,9995⁵ ≈ 99,75%`, từ khoảng 22 phút lỗi mỗi tháng thành khoảng 108 phút. Song song: khoảng 6 ms *trung bình*, nhưng bằng cái chậm nhất trong 5, nên p99 tệ hơn; độ sẵn sàng **không đổi** vì vẫn cần đủ cả 5.

Còn thiếu: độ trễ đuôi, serialize, retry, dữ liệu không nhất quán giữa 5 nguồn đọc ở 5 thời điểm, và công sức ghép dữ liệu, phân trang, sắp xếp mà `JOIN` làm sẵn. Muốn giữ độ sẵn sàng: cho phép thiếu một phần (fallback) hoặc sao chép dữ liệu cần đọc.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Không: rối trong một tiến trình thành rối qua mạng. Dọn ranh giới trước. (b) Hợp lệ (cô lập lỗi, tài nguyên). Cần: lượng heap, tần suất. Phương án rẻ hơn: chạy cùng JAR ở nhóm instance riêng chỉ xử lý PDF. (c) Không đủ: sở thích công nghệ; chi phí là vận hành thêm một nền tảng. (d) **Hợp lệ nhất.** Cần: vì sao chờ? Nếu do test chậm hoặc quy trình duyệt thì tách không chữa được. (e) Không: nhân bản monolith cũng scale; cần số chỉ ra một phần cần scale khác phần còn lại.
</details>

### E4
<details><summary>Xem đáp án</summary>

| Module | Sở hữu | API | Phát sự kiện | "Bệnh nhân" là |
| :--- | :--- | :--- | :--- | :--- |
| Lịch hẹn | ca khám, lịch bác sĩ | đặt/đổi/hủy | `AppointmentBooked/Cancelled` | tên + sđt |
| Bệnh án | lần khám, chẩn đoán | đọc/ghi bệnh án | `VisitCompleted` | tiền sử, dị ứng |
| Kê đơn | đơn thuốc | kê, tra tương tác | `PrescriptionIssued` | cân nặng, dị ứng |
| Kho thuốc | tồn, lô, hạn dùng | giữ/xuất thuốc | `StockLow` | không biết bệnh nhân |
| Thanh toán | hóa đơn, bảo hiểm | lập hóa đơn | `InvoicePaid` | người trả tiền, mã bảo hiểm |
| Nhắc lịch | mẫu tin, nhật ký gửi | — (nghe sự kiện) | — | số điện thoại |

Kê đơn và bệnh án có thể là một module: chúng chia sẻ dị ứng và thường đổi cùng nhau. Bắt đầu gộp, tách khi có lý do. Bệnh án có yêu cầu bảo mật riêng: ứng viên tách sớm nhất.
</details>

### E5
<details><summary>Xem đáp án</summary>

Kỳ vọng ba thông báo: phụ thuộc vào kiểu *không được công khai* của module khác; *cycle* giữa các module; và trường hợp ba cũng là truy cập kiểu nội bộ (nếu repository nằm ở `internal`). Nếu repository để `public` ngay ở package gốc thì Modulith **không** báo: công cụ chỉ gác thứ bạn đã khai là nội bộ.
</details>

### E6
<details><summary>Xem đáp án</summary>

**Sự kiện:** `order` phát `OrderCancelled`, `inventory` nghe và nhả hàng. Vòng biến mất: `inventory → order` (chỉ biết kiểu sự kiện), còn `order → inventory` cho `reserve()`. Khoan, vẫn là vòng ở mức kiểu! Phải cho cả hai chiều cùng hướng: hoặc `inventory` sở hữu lệnh nhả (`order` gọi `inventory.release(orderId)`), hoặc cả giữ hàng cũng qua sự kiện, hoặc đặt sự kiện ở phía `inventory`/module chung nhỏ.

**Không sự kiện:** `order` gọi `inventory.reserve()` và `inventory.release()`. `inventory` không cần hỏi `order` điều gì. Đơn giản nhất, một chiều.

So sánh: gọi trực tiếp cho kết quả ngay, dễ theo dõi, nhưng `order` phải biết mọi bên quan tâm. Ở đây chỉ có một bên nên gọi trực tiếp là hợp lý. **Bài học:** sự kiện không tự động gỡ vòng; phải vẽ lại mũi tên `import` sau khi đổi.
</details>

### E7
<details><summary>Xem đáp án</summary>

Làm từng module một, bắt đầu với cái ít người đọc nhất (`support`):

| Bước | Thay đổi | Kiểm tra trước khi đi tiếp | Quay lại |
| :---: | :--- | :--- | :--- |
| 1 | mọi nơi đọc/ghi cột ghi chú đi qua API của `support` | tìm trong code: không còn SQL chạm cột này | revert code |
| 2 | tạo `support.customer_note(customer_id, note)` | — | xóa bảng |
| 3 | ghi cả hai nơi trong cùng transaction | job so khớp: dòng mới khớp 100% | tắt cờ |
| 4 | chép dữ liệu cũ theo lô | số dòng và checksum khớp | chạy lại được vì lũy đẳng |
| 5 | đọc từ bảng mới, sau cờ | lỗi, độ trễ, so khớp vài ngày | bật lại cờ cũ |
| 6 | ngừng ghi cột cũ | một chu kỳ nghiệp vụ, gồm cuối tháng | ghi lại; dữ liệu cũ thiếu phần mới |
| 7 | xóa cột | có bản sao lưu | khôi phục từ sao lưu: **điểm khó quay lại** |

`customer_id` là thứ duy nhất dùng chung. Khóa ngoại chéo schema: chấp nhận khi còn chung DB, bỏ trước khi tách. Bước 1 quan trọng nhất và hay bị bỏ: chưa gom truy cập về một chỗ thì không thể ghi hai nơi một cách tin cậy.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Distributed monolith: chung DB, 19/30 deploy theo thứ tự, 4,2 repo mỗi yêu cầu, 7/11 sự cố do lệch phiên bản.

**2.** Không. 60 req/s nằm trong khả năng của một instance; chạy 2–3 instance để dự phòng.

**3.** Đích: **2 đơn vị triển khai**. (i) Một modular monolith gộp 22 service, chia khoảng 5–6 module theo năng lực; ba service `order*` thành một module. (ii) `image-resize` giữ riêng: tài nguyên khác hẳn, không dính dữ liệu, ít đổi. Ranh giới của nó *thật*.

**4. Ba tháng:**
- Tháng 1: gộp `order`, `order-item`, `order-status` (96% đổi cùng nhau: lợi lớn nhất, rủi ro thấp nhất vì đã chung DB). Đổi lời gọi HTTP thành gọi hàm, giữ URL cũ ở gateway.
- Tháng 2: gộp các service nằm trên luồng đặt hàng. Đo p99 và số lời gọi: 14 → còn 1–2.
- Tháng 3: phần còn lại; thêm Modulith verify, gán chủ cho từng bảng. Cân nhắc bỏ Kubernetes tự quản.

**5. Phản đối thường gặp:**
- "Đi lùi à?" → Đo bằng thời gian giao tính năng và số sự cố, không đo bằng số service.
- "Sau này lớn thì sao?" → Module rõ ranh giới tách ra trong vài tuần; hiện tại ranh giới sai nên lớn lên càng khổ.
- "Một lỗi làm chết tất cả" → Hiện đã như vậy: 14 lời gọi đồng bộ nối tiếp. Nhiều instance + bulkhead cho cô lập tốt hơn hiện tại.

**Sai phổ biến:** đề xuất thêm service mesh, tracing, contract test để "quản lý độ phức tạp". Với 7 người, bỏ độ phức tạp rẻ hơn quản lý nó.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Ranh giới rõ/mờ là chất lượng thiết kế; triển khai chung/riêng là cách chạy. Hai thứ độc lập.
2. Mất tính nhất quán tại một thời điểm, transaction, sắp xếp/phân trang trong DB; thêm độ trễ và cách lỗi mới.
3. Đúng: nhịp deploy, đội chờ nhau, tài nguyên khác hẳn. Sai: code rối, công nghệ mới, "để scale" không có số.
4. Phân tán về hình thức, dính nhau về hành vi. Các phần luôn đổi cùng nhau là một phần; gộp là sửa ranh giới.
5. Chung DB thì đổi schema vẫn phải phối hợp: tách tiến trình xong vẫn không độc lập, lại thêm chi phí mạng.
</details>
