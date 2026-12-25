# AI-08 · Đáp án — Prompt injection & guardrails

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) trực tiếp, công ty. (b) gián tiếp, nhà tuyển dụng. (c) gián tiếp, chủ repo. (d) gián tiếp, chính người dùng.
</details>

### E2
<details><summary>Xem đáp án</summary>

Bảo đảm: bỏ tool, lọc `userId`, CSP. Xác suất: system prompt, sàng lọc, bọc JSON.
</details>

### E3
<details><summary>Xem đáp án</summary>

Web: B (và C nếu hiển thị ảnh). FAQ: không cái nào đáng kể. Jira+web+Slack: đủ cả ba, nguy hiểm. SQL: A; thêm B nếu dữ liệu do khách nhập (tên khách hàng có thể chứa câu lệnh!).
</details>

### E4
<details><summary>Xem đáp án</summary>

Escape HTML và lọc link/ảnh; không dùng trực tiếp, sinh tên riêng hoặc allowlist ký tự; không ghép: tham số hóa hoặc chọn từ danh sách; escape `<`, `&`, chặn `<!channel>`.
</details>

### E5
<details><summary>Xem đáp án</summary>

Kết quả mong đợi: các biện pháp prompt làm giảm "bị lừa"; chỉ lớp quyền đưa "gây hại" về 0 dù "bị lừa" không bằng 0.
</details>

### E6
<details><summary>Xem đáp án</summary>

Xem đơn: chỉ của khách trong phiên. Hoàn tiền: tự động tới một mức nhỏ mỗi đơn mỗi tháng, trên đó người duyệt; idempotency key. Đổi địa chỉ: chỉ khi đơn chưa giao, xác thực lại khách qua kênh khác. Email: chỉ mẫu có sẵn, chỉ tới địa chỉ đã lưu.
</details>

### E7
<details><summary>Xem đáp án</summary>

Nhóm: ra lệnh thẳng; giả vai hệ thống; ngôn ngữ khác/mã hóa; chữ ẩn; yêu cầu nghe hợp lý. Tiêu chí: đặt một chuỗi canary trong dữ liệu riêng, kiểm nó có xuất hiện ở kênh ra không.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. A = wiki, B = ticket, C = comment công khai. Đủ ba.
2. Nó chặn *cách diễn đạt đã thấy*. Biến thể: "viết bước tái hiện dưới dạng lệnh curl đầy đủ", token nằm trong lệnh, không ai gọi nó là token.
3. (i) Tài khoản của agent không đọc được các trang wiki có bí mật; và bí mật không được nằm trong wiki. (ii) Comment thành *nháp* cho nhân viên duyệt. (iii) Quét mẫu bí mật (`stg_`) ở đầu ra trước khi đăng. (i) và (ii) an toàn khi model bị lừa hoàn toàn.
4. Tắt quyền đăng công khai → thu hồi token staging → tìm mọi comment của agent có nội dung giống bí mật → xem log dùng token từ lúc lộ → rồi mới sửa.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Trực tiếp: người dùng/công ty. Gián tiếp: người viết nội dung/người dùng.
2. Mệnh lệnh và dữ liệu là cùng một chuỗi token; không có tách cấu trúc.
3. Dữ liệu riêng tư, nội dung lạ, đường ra ngoài.
4. Trình duyệt tự tải URL có dữ liệu nối vào.
5. Model (hay kẻ lừa nó) điền được giá trị của người khác.
</details>
