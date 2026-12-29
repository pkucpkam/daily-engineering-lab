# LEAD-03 · Đáp án — Tạo đồng thuận kỹ thuật và ảnh hưởng không cần chức danh

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Tự quyết, báo lại. (b) Một người quyết sau khi hỏi 12 đội; hoặc consent, vì mọi người sống cùng nó. (c) Consent: ảnh hưởng đời sống từng người. (d) Người chỉ huy sự cố quyết ngay.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a), (c) là sự thật: đo được, nhưng phải hỏi "không chịu nổi *bao nhiêu*?" và "nhanh hơn ở *đâu*?". (b), (d) là ưu tiên: cần người chịu trách nhiệm về mục tiêu quyết.
</details>

### E3
<details><summary>Xem đáp án</summary>

Có thể: họ là người duy nhất hiểu chúng và lo mất vai trò; họ từng thấy lần viết lại trước làm sai số liệu; hiệu năng thật sự phụ thuộc vào việc chạy gần dữ liệu. Mỗi lý do cần một câu trả lời khác nhau, nên phải *hỏi*.
</details>

### E4
<details><summary>Xem đáp án</summary>

Mẫu: "Đề nghị: mọi service trả lỗi theo một định dạng (2 trang đầu đủ để quyết). @Hà quyết vào thứ Sáu 12/06. @Nam: §3 có làm khó app mobile không? @Vy: §4 ảnh hưởng dashboard của chị thế nào? Tên trường sẽ bàn trong PR."
</details>

### E5
<details><summary>Xem đáp án</summary>

Xem phần đáp án trong `lab/solutions/comments.md`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Cũng ở đó. Lỗi hay gặp: liệt kê thảo luận thay vì quyết định, và quên ghi cái giá phải trả.
</details>

### E7
<details><summary>Xem đáp án</summary>

"Từ tháng 11, nhà phát triển ngừng vá lỗi bảo mật cho phiên bản cơ sở dữ liệu ta đang dùng. Sau mốc đó, một lỗ hổng mới sẽ không có bản sửa, và kiểm toán khách hàng sẽ ghi nhận. Nâng cấp cần 15 ngày công và một lần ngừng 30 phút vào đêm Chủ nhật. Tôi cần anh/chị đồng ý lịch ngừng trước 15/09." (Ngày trong ví dụ là giả định; tra lịch hỗ trợ thật trước khi gửi.)
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Bình lo *gánh nặng vận hành* của đội nhỏ. Khoa lo *tốc độ giao hàng*. Cả hai cùng khổ vì deploy: Bình là người bị gọi khi rollback, Khoa là người chờ 2 tuần. Điểm chung: "deploy hiện nay vừa chậm vừa nguy hiểm".

**2.** Đo được: vì sao 2 tuần mới deploy một lần, build chậm ở đâu, tách module khuyến mãi thì bớt mấy lần rollback, trực thêm một hệ tốn bao nhiêu giờ. Ưu tiên: chấp nhận bao nhiêu công vận hành để đổi lấy tốc độ.

**3.** Với Bình: "Anh là người biết rõ nhất hệ này gãy ở đâu. Chín lần rollback năm ngoái, anh thấy chúng giống nhau ở điểm gì?" Với Khoa: "Ở chỗ cũ, trước khi tách, họ đã làm gì để deploy hằng ngày? Phần nào làm được ở đây mà không cần tách?"

**4.** Không tách service. Bốn tuần: (i) giảm build từ 55 xuống dưới 15 phút; (ii) tạo ranh giới module cho khuyến mãi *trong* monolith, đặt sau feature flag để tắt mà không cần rollback. Số đánh giá: số lần deploy mỗi tuần (mục tiêu 2), số rollback. Nếu đạt mà vẫn chậm vì các đội giẫm chân nhau, đó là bằng chứng cho Khoa; nếu hết chậm, là bằng chứng cho Bình. Và module đã có ranh giới thì tách sau này rẻ hơn nhiều ([ARCH-11](../../backend-architecture/11-modular-monolith-vs-microservices/README.md)). Bước này có giá trị dù ai đúng.

**5.** Ghi phản đối và dấu hiệu xem lại vào ADR, nhờ người quyết chốt, và hỏi thẳng: "Anh/em có cam kết làm hết sức trong 4 tuần này không? Nếu không, điều gì còn thiếu?" Nếu vẫn ngấm ngầm chống lại thì đó là chuyện làm việc cùng nhau, nói riêng, cùng quản lý trực tiếp, không phải thêm một cuộc họp kỹ thuật.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Để người bị ảnh hưởng nhất không gặp bất ngờ và góp được vào vấn đề. Mang vấn đề kèm số đo, chưa mang giải pháp.
2. Consent: "có ai thấy điều này gây hại không chấp nhận được không?". Đồng thuận: "mọi người có cùng muốn không?".
3. Sự thật: đo hoặc thử. Ưu tiên: người chịu trách nhiệm về mục tiêu quyết, sau khi nghe cái giá của mỗi hướng.
4. Người phản đối nói rõ trước khi quyết và làm hết sức sau đó. Người quyết nghe thật, ghi lại phản đối và điều kiện xem lại.
5. Làm trước và có số; bắt đầu từ đội đang đau; giảm chi phí theo bằng thư viện hoặc PR làm sẵn; để đội khác kể; đặt làm mặc định.
</details>
