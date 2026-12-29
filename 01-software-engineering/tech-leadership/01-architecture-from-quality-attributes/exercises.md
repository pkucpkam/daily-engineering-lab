# LEAD-01 · Bài tập — Kiến trúc bắt đầu từ thuộc tính chất lượng

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Viết lại
Đổi thành kịch bản có số (tự giả định, ghi rõ giả định): (a) "Tìm kiếm phải nhanh". (b) "Hệ thống phải dễ kiểm thử". (c) "Không được mất dữ liệu".

### E2. Tính nhẩm
(a) 99,95% là bao nhiêu phút mỗi tháng? (b) Ba thành phần 99,9% nối tiếp? (c) Muốn cả chuỗi bốn thành phần đạt 99,9% thì mỗi cái cần khoảng bao nhiêu?

### E3. Nhạy cảm hay đánh đổi?
(a) TTL của cache. (b) Số partition của topic. (c) Nhân bản đồng bộ. (d) Mã hóa mọi cột.

### E4. Đảo ngược được không?
Xếp theo độ khó đảo ngược: chọn thư viện JSON; khóa chia dữ liệu theo khách; format sự kiện cho 6 đội khác; bật một feature flag; đổi tên một class nội bộ.

## 🟡 L2 — Apply

### E5. Chạy lab
- [ ] Thay số trong [lab/](./lab/README.md) bằng chuỗi phụ thuộc thật của một luồng bạn biết.
- [ ] Viết một câu kết luận mà người không biết kỹ thuật hiểu được.

<details><summary>💡 Hint</summary>Chỉ đếm thứ mà *hỏng thì luồng hỏng*. Cache hỏng mà vẫn đọc được DB thì không tính.</details>

### E6. Risk storming một mình
Chọn sơ đồ của Project 1. Viết 8 rủi ro, chấm khả năng và hậu quả.
- [ ] Ba rủi ro nặng nhất có hành động, người, và ngày.
- [ ] Ít nhất hai rủi ro không phải kỹ thuật thuần (người, quy trình, nhà cung cấp).

<details><summary>💡 Hint</summary>Hỏi từng mũi tên: chậm thì sao, chết thì sao, trả sai thì sao?</details>

### E7. Một fitness function thật
Chọn một quyết định trong một ADR có sẵn và viết kiểm tra tự động cho nó.
- [ ] Cố tình vi phạm và thấy build đỏ. Thông báo lỗi trỏ về ADR.

<details><summary>💡 Hint</summary>Script 10 dòng đếm `import` cũng là fitness function.</details>

## 🔴 L3 — Deep

### E8. Yêu cầu 99,99%
```text
Giám đốc kinh doanh: "Hợp đồng với khách lớn ghi 99,99%. Đối thủ cũng ghi vậy."
Hệ hiện tại, luồng đặt hàng: LB 99,99% → app (2 bản) → PostgreSQL 1 primary + 1 standby (chuyển tay, ~25 phút)
   → cổng thanh toán (SLA của họ 99,9%) → dịch vụ email (đồng bộ, 99,5%)
12 tháng qua: 9 sự cố, tổng 410 phút. 4 do deploy, 2 do DB, 2 do cổng thanh toán, 1 do email.
Phạt: 10% phí tháng nếu dưới cam kết. Phí hợp đồng: 200 triệu/tháng.
```
1. 99,99% là bao nhiêu phút mỗi tháng? Năm qua đạt bao nhiêu?
2. Vì sao luồng này *không thể* đạt 99,99% như đang thiết kế, dù app hoàn hảo?
3. Ba việc nên làm trước, theo tỉ số phút-cứu-được trên công. Dựa vào số sự cố.
4. Đề xuất cách định nghĩa cam kết để vừa ký được vừa trung thực.
5. Viết đoạn 5 câu gửi giám đốc kinh doanh.
- [ ] Đoạn văn không có thuật ngữ nào người đó không biết, và có một lựa chọn để họ quyết.

## 🏆 Challenge
Chạy một buổi risk storming thật 60 phút ở công ty với ít nhất ba người. Sau đó ghi: rủi ro nào bạn chưa từng nghĩ tới, và ai nói ra nó?

---
➡️ Đáp án: [solutions.md](./solutions.md)
