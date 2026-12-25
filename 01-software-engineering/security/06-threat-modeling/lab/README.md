# SEC-06 · Lab — Threat model cho Project 1

> **Mục tiêu:** một trang, thành ticket thật. **Thời lượng:** 60 phút, bấm giờ · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Bài trên giấy; không cần công cụ.

Đối tượng: [Project 1](../../../../04-projects/01-distributed-backend-system/README.md) (đơn hàng, kho, thanh toán, Kafka). Làm được trước khi viết dòng mã nào, và nên vậy.

## 1. Vẽ (10')
DFD bằng Mermaid hoặc giấy. 5–12 hình. Ghi *dữ liệu* trên mỗi mũi tên.

## 2. Ranh giới (5')
Kẻ và đánh số mũi tên cắt ranh giới. Bao nhiêu? ______

## 3. STRIDE (25')
Mỗi mũi tên cắt ranh giới, 3 phút. Ghi nhanh, chưa đánh giá.

| Luồng | S/T/R/I/D/E | Câu chuyện: "kẻ X làm Y để được Z" |
| :---: | :---: | :--- |
| | | |

Bí thì hỏi: *Nếu request này đến hai lần? Từ người khác? Sửa một số? Lớn gấp 1.000 lần? Do nhân viên gửi?*

## 4. Xếp hạng (10')
Top 5 theo bảng ở [README §3.4](../README.md). Mỗi cái: giảm / loại bỏ / chuyển / chấp nhận.

## 5. Ticket (10')
Ba ticket, mỗi cái có *test chứng minh*:

| Mối đe dọa | Biện pháp | Test | Tín hiệu giám sát |
| :--- | :--- | :--- | :--- |
| | | | |

## 6. Đối chiếu
Chỉ sau khi xong, so với bảng ở README §3.3. Bạn bỏ sót gì? Bạn có gì mà bảng đó không có?

## 7. Attack tree
Mục tiêu: "có hàng mà không trả tiền". Tìm nhánh rẻ nhất cho kẻ tấn công. Biện pháp của bạn có chặn đúng nhánh đó không?

## Kỳ vọng
Hay bị bỏ sót: ai được *ghi vào topic Kafka*, và chuyện gì xảy ra khi kho dữ liệu thử nghiệm chứa bản sao của production.

## 🧹 Teardown
Đưa bản vẽ và bảng vào design doc của dự án; đặt nhắc xem lại sau 6 tháng.

## Khi gặp lỗi
- Quá nhiều mối đe dọa: chỉ giữ thứ chạm tới tiền, dữ liệu khách, hoặc quyền quản trị.
