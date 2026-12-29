# LEAD-03 · Gợi ý cho lab

| # | Loại | Trả lời |
| ---: | :--- | :--- |
| 1 | **Chặn, có bằng chứng** | Đúng. Giữ `errorCode` như trường mở rộng cho tới khi bản app cũ còn dưới 2%. RFC 9457 cho phép thêm trường. |
| 2 | Sở thích | Chọn theo quy ước đang dùng nhiều nhất trong API, quyết trong PR. Không bàn ở đây. |
| 3 | **Lo ngại chưa nói rõ** | Đừng trả lời bằng chữ. Gọi cho Phúc. |
| 4 | Câu hỏi, và là lời đề nghị | Có: một thư viện cho Spring Boot, đội Tú viết. Đây là thứ biến RFC thành việc dễ. |
| 5 | Chặn, sửa được | Thêm luật: `detail` chỉ nhận câu viết sẵn, không nhận message của exception. Thư viện làm sẵn; có test. |
| 6 | Lạc đề | Ý riêng, mở RFC khác nếu muốn. Không giữ RFC này lại chờ. |
| 7 | Ràng buộc thật | Không bắt sửa hết trong quý. Service mới dùng ngay; service cũ khi đụng tới. |
| 8 | Sở thích | Cảm ơn, bỏ qua. |
| 9 | Đồng ý | Hỏi thêm một câu: "Phần nào sẽ tốn công nhất cho đội kho?" Đồng ý nhanh có khi là chưa đọc. |

**Hai comment quyết định:** số 1 và số 3. Số 1 vì làm sai là hỏng 30% người dùng. Số 3 vì ba chữ từ người giữ hệ rủi ro nhất: có thể Phúc đang bị ràng buộc bởi giao kèo với đối tác thanh toán, thứ RFC chưa hề nhắc tới. Số 7 là tín hiệu quan trọng thứ ba: phạm vi "sửa toàn bộ trong quý" là phần yếu nhất của RFC.

**Lỗi của chính RFC:** không ghi người quyết, chỉ có một phương án khác, và gộp hai quyết định (định dạng nào, và khi nào đổi) làm một.

## Mẫu quyết định

> **Quyết định (Hà, 12/06).** API mới trả lỗi theo RFC 9457, có `traceId`. Service cũ đổi khi có việc khác đụng tới; không có hạn chung. Giữ `errorCode` tới khi app cũ còn dưới 2% (Nam theo dõi). `detail` không chứa message của exception.
> **Vì sao:** cắt được phần dò lỗi đã kéo dài hai sự cố quý trước.
> **Mất:** hai định dạng cùng tồn tại khoảng một năm.
> **Phản đối đã ghi:** API thanh toán giữ nguyên vì hợp đồng với đối tác cố định định dạng (Phúc). Xem lại khi ký lại hợp đồng.
> **Bước đầu:** Tú phát hành thư viện trước 26/06; Linh dùng thử ở service đơn hàng mới.

Lý do của Phúc trong mẫu này là giả định. Trong đời thật bạn chỉ biết sau khi gọi.
