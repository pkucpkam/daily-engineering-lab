# Review mẫu

> ⚠️ Chỉ mở sau khi đã viết review của mình. Thứ tự theo mức quan trọng.

## Chặn

1. **[Mục 1–3] Vấn đề nằm sai chỗ.** Vấn đề thật ở mục 3: gọi SMS/email *trong transaction đặt hàng*. Nhà cung cấp chậm thì đơn chậm, giữ luôn connection DB. Doc mở đầu bằng Kafka nên không ai bàn về nó. Đề nghị đổi tên: "Đặt hàng không phụ thuộc nhà cung cấp thông báo".
2. **[Mục 4] Sai phép tính 1.000 lần.** 40.000 / 86.400 giây ≈ **0,46** thông báo/giây, không phải 460. Kể cả đỉnh gấp 20 lần cũng dưới 10/giây. Toàn bộ quy mô (5 broker, 50 partition) dựa trên số sai này.
3. **[Mục 5] Thiếu phương án rẻ hơn hẳn.** Bảng outbox trên PostgreSQL và một worker giải quyết đúng vấn đề ở mục 3, thừa sức cho 10/giây, không thêm hệ mới. "Cũ" không phải tiêu chí.
4. **[Mục 4] Ghi DB và gửi Kafka là hai việc tách rời.** App chết ở giữa thì đơn có mà thông báo mất; gửi trước rồi rollback thì báo đơn không tồn tại. Cần outbox ([DIST-11](../../../../distributed-systems/11-outbox-pattern/README.md)), và khi đã có outbox thì xem lại câu 3.
5. **[Mục 4] Hiểu sai exactly-once.** Nó không bao gồm lời gọi SMS. Crash sau khi gửi, trước khi commit offset → gửi trùng ([DIST-10](../../../../distributed-systems/10-delivery-semantics/README.md)). Cần khử trùng theo `eventId` và idempotency key nếu nhà cung cấp có.
6. **[Mục 4] Dữ liệu cá nhân giữ vĩnh viễn.** Ngày sinh, địa chỉ, số điện thoại trong topic không bao giờ xóa. Không cần cho việc gửi tin, và không đáp ứng được yêu cầu xóa dữ liệu. Chỉ gửi id và trường cần dùng, đặt thời hạn.
7. **[Mục 6] Không có đường lui.** Chuyển hết một lần, xóa code cũ cùng lúc, tối thứ Sáu. Đề nghị: cờ bật theo phần trăm, giữ đường cũ hai tuần, deploy đầu tuần.
8. **[Thiếu] Khi hỏng thì sao?** SMS chết 2 giờ? Lỗi vĩnh viễn (số sai)? Worker chết, ai biết? Tin "đơn đã đặt" gửi trễ 3 giờ còn nên gửi không?

## Câu hỏi

9. **[Mục 2] Khi nào thì coi là xong?** Không mục tiêu nào đo được. "Thỉnh thoảng bị chậm" là bao nhiêu phần trăm, chậm mấy giây? Đề xuất: p99 đặt hàng không đổi khi nhà cung cấp trễ 10 giây; 99,9% tin gửi trong 60 giây.
10. **[Mục 7] Ai trực cụm Kafka?** Mã nguồn mở không miễn phí: máy chủ, nâng cấp, người biết xử lý lúc 3 giờ sáng.

## Gợi ý

11. **[Mục 8] Giám sát là điều kiện để bật**, không phải việc sau: số tin đang chờ, tuổi tin cũ nhất, tỷ lệ lỗi theo nhà cung cấp.
12. **[Đầu trang] "Cả team" duyệt nghĩa là không ai duyệt.** Ghi tên và hạn. Và code đã xong 70% thì review này đến muộn: lần sau gửi nháp ngay khi có mục 3.

---

**Cách nói với tác giả.** Mở đầu bằng điều đúng: Minh đã tìm ra vấn đề thật (gọi ngoài trong transaction) và hướng tách ra bất đồng bộ là đúng. Rồi tới câu 2 và 3, vì chúng đổi cả thiết kế; các góp ý còn lại có thể không cần nữa.
