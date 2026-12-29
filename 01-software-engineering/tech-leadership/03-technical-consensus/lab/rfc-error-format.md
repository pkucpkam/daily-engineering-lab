# RFC-031: Một định dạng lỗi chung cho mọi API

> Tình huống hư cấu dùng cho lab LEAD-03.

**Tác giả:** Tú · **Mở:** 18 ngày trước · **Trạng thái:** đang góp ý · **Người quyết:** *(trống)*

**Vấn đề.** 9 service trả lỗi theo 5 kiểu. App mobile có 340 dòng code chỉ để đoán lỗi. Quý trước, hai sự cố kéo dài thêm khoảng 40 phút vì không nối được lỗi ở app với log ở server.

**Đề nghị.** Mọi service trả lỗi theo RFC 9457 (`application/problem+json`), thêm trường `traceId`. Đổi trong quý này. Các service cũ phải sửa toàn bộ.

**Phương án khác.** Không làm gì.

---

## Comment

1. **Nam (mobile):** Ủng hộ. Nhưng app bản cũ vẫn đọc trường `errorCode`. 30% người dùng chưa cập nhật app. Bỏ trường đó thì họ thấy màn hình trắng.
2. **Vy (báo cáo):** `traceId` hay `trace_id`? Cả công ty nên dùng snake_case.
3. **Phúc (thanh toán):** Không khả thi.
4. **Linh (đơn hàng):** Có thư viện chung không, hay mỗi đội tự viết?
5. **Đạt (bảo mật):** `detail` có thể lộ câu SQL hoặc tên bảng nếu ai đó đưa thẳng message của exception vào.
6. **Khôi (nền tảng):** Sao không nhân dịp này chuyển hết sang gRPC?
7. **Hạnh (đơn hàng):** Quý này đội em đã kín việc, không nhận thêm được.
8. **Vy (báo cáo):** Tiêu đề RFC nên viết bằng tiếng Anh.
9. **Quân (kho):** Đồng ý.
