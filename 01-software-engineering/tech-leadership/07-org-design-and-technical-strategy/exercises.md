# LEAD-07 · Bài tập — Tổ chức, Conway và chiến lược kỹ thuật

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Kiểu đội nào?
(a) Đội lo toàn bộ luồng trả góp. (b) Đội cung cấp template và pipeline. (c) Hai chuyên gia ngồi 6 tuần với đội khác để dạy viết test. (d) Đội giữ thuật toán chấm điểm tín dụng.

### E2. Chiến lược hay không?
(a) "Mọi API công khai phải tương thích ngược ít nhất 12 tháng, chấp nhận giữ code cũ lâu hơn." (b) "Nâng cao độ ổn định." (c) "Chuyển sang Kubernetes trong Q2." (d) "Ta mua mọi thứ không trực tiếp ảnh hưởng tới giá vé."

### E3. Đoán kiến trúc
Công ty có ba văn phòng ở ba nước, mỗi nơi một đội full-stack, ít họp chung. Hệ thống sau hai năm sẽ trông thế nào?

### E4. Hai giờ sáng
Đội 6 người, 11 service. Số người xử lý được từng cái: 6,5,5,4,3,2,1,1,1,0,0. Kết luận gì? Làm gì đầu tiên?

## 🟡 L2 — Apply

### E5. Đo và vẽ lại
Làm [lab/](./lab/README.md).
- [ ] Tính tỉ lệ thay đổi cần từ hai đội trước và sau đề xuất.
- [ ] Nêu một thứ *xấu đi* trong đề xuất của bạn.

<details><summary>💡 Hint</summary>Nhìn cặp hệ thống nào luôn đổi cùng nhau, rồi hỏi vì sao chúng ở hai đội.</details>

### E6. Chẩn đoán
Viết phần chẩn đoán cho đội bạn, tối đa 60 chữ.
- [ ] Có một con số đo được. Đọc cho hai đồng nghiệp; họ có gật không?

<details><summary>💡 Hint</summary>Đừng viết giải pháp. "Ta thiếu Kafka" không phải chẩn đoán.</details>

### E7. Ba nguyên tắc
Viết ba nguyên tắc cho Project 1–3 của lộ trình này.
- [ ] Với mỗi cái: một phương án cụ thể bị nó loại, và một hoàn cảnh mà chọn ngược lại là đúng.

<details><summary>💡 Hint</summary>"Chỉ dùng PostgreSQL cho tới khi có số đo chứng minh không đủ" loại bỏ những gì?</details>

## 🔴 L3 — Deep

### E8. Nền tảng 14 người
```text
Công ty: 60 kỹ sư, 7 đội sản phẩm, 1 đội nền tảng 14 người (lập 18 tháng trước).
Nền tảng: 9 công cụ. Dùng thật: pipeline 7/7 đội; cổng API nội bộ 2/7; bảng điều khiển triển khai 1/7; 6 công cụ khác 0–1/7.
Ticket gửi nền tảng: 210/tháng, chờ trung vị 4 ngày. 62% là "cấp quyền" và "tạo DB".
Thời gian đưa thay đổi lên production của đội sản phẩm: 11 ngày, y như 18 tháng trước.
CEO: "14 người đang làm gì?" Trưởng nền tảng: "Cần thêm 5 người để xử lý ticket."
```
1. Chẩn đoán: vấn đề thật là gì? Dùng số.
2. Thêm 5 người thì sao?
3. Viết ba nguyên tắc cho đội nền tảng. Mỗi cái loại bỏ điều gì đang làm?
4. Kế hoạch 90 ngày, trong đó có việc *dừng*.
5. Trưởng nền tảng là người giỏi và đang tự ái. Bạn mở lời thế nào?
- [ ] Kế hoạch có một chỉ số của *đội sản phẩm*, không chỉ của đội nền tảng.

## 🏆 Challenge
Viết chiến lược kỹ thuật hai trang cho đội bạn, theo mẫu §4.2. Đưa ba người đọc: một người mới, một người lâu năm, một người ngoài kỹ thuật. Ghi chỗ mỗi người dừng lại hỏi.

---
➡️ Đáp án: [solutions.md](./solutions.md)
