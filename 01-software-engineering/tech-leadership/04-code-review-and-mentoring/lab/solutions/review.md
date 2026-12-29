# LEAD-04 · Gợi ý review PR #482

| # | Mức | Vấn đề | Hậu quả | Hướng sửa |
| ---: | :--- | :--- | :--- | :--- |
| 1 | **Chặn** | Không kiểm đơn thuộc về người gọi | ai đăng nhập cũng hủy được đơn của người khác, chỉ cần đổi số | tìm theo `id` *và* khách hiện tại, không có thì 404 |
| 2 | **Chặn** | Hoàn tiền trong transaction, không có mã chống trùng | bấm hai lần: cả hai cùng thấy `PAID`, hoàn hai lần. Hoặc hoàn xong mà DB rollback: tiền đi, đơn vẫn `PAID` | đổi trạng thái có điều kiện `UPDATE … WHERE status = 'PAID'` trước, gửi lệnh hoàn qua outbox với khóa `refund-{orderId}` |
| 3 | **Chặn** | `ADD COLUMN … NOT NULL` không có giá trị mặc định | trên bảng đã có dữ liệu thì lệnh lỗi ngay, deploy dừng. Và bản cũ còn chạy sẽ `INSERT` hỏng | cho phép NULL: đơn chưa hủy vốn không có lý do |
| 4 | **Chặn** | `CREATE INDEX` không có `CONCURRENTLY` | chặn mọi lần ghi vào `orders` trong lúc quét 70 triệu dòng | `CREATE INDEX CONCURRENTLY`, tách file riêng. Hỏi thêm: truy vấn nào cần index này? |
| 5 | Chặn | Cộng kho bằng đọc rồi ghi | hai đơn hủy cùng lúc mất một lần cộng | `UPDATE product SET stock = stock + ? WHERE id = ?` |
| 6 | Hỏi | Đơn không ở trạng thái `PAID` thì trả 200 như đã hủy; `.get()` với id lạ thành 500 | khách tưởng đã hủy | 409 kèm lý do; 404 |
| 7 | Hỏi / Nhỏ | Log in cả `order` (dữ liệu cá nhân); test chỉ kiểm có gọi `refund` | lộ địa chỉ trong log; mọi lỗi ở trên đều qua được test | log `orderId`; test hủy hai lần, hủy đơn người khác, kiểm trạng thái và kho |

**Hai cái nặng nhất:** 1 và 2, vì mất tiền và lộ quyền ngay từ request đầu tiên. Số 3 sẽ tự lộ khi deploy nên ít nguy hiểm hơn, dù chắc chắn xảy ra.

Tên biến `p`, nối chuỗi trong log: để formatter và lần sau.

## Mẫu đoạn mở đầu

> Minh ơi, luồng hủy đơn đọc rất dễ theo, và em đã nhớ tới cả hoàn kho lẫn hoàn tiền. Có **bốn điểm chặn** liên quan tới tiền, quyền và migration; anh ghi chi tiết ở từng dòng. Hai điểm đầu hơi khó nói qua comment, chiều nay mình ngồi 20 phút nhé? Anh nghĩ nên tách migration thành PR riêng để lên trước.

Bốn điểm chặn đúng là nhiều với người mới. Vì vậy phần khó được chuyển thành buổi ngồi cùng thay vì mười lượt comment. Điểm 5 cũng chặn, nhưng cùng một bài học với điểm 2 (đọc rồi ghi), nên dạy luôn trong buổi đó.

Câu nên hỏi trong buổi ngồi: *"Nếu khách bấm nút hai lần thật nhanh thì từng dòng chạy thế nào?"* Để Minh tự tìm ra; lần sau em sẽ tự hỏi câu đó.
