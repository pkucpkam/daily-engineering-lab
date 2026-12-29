# LEAD-02 · Bài tập — Ước lượng, dự báo và quản lý rủi ro dự án

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Phân loại
Ước lượng, mục tiêu hay cam kết? (a) "Tết phải có." (b) "Khoảng 3–6 tuần, tùy API của họ." (c) "Hợp đồng ghi giao 01/09." (d) "Tôi nghĩ tuần sau xong."

### E2. Ba nhánh
Ba phần làm song song, mỗi phần 85% xong đúng hẹn, độc lập. Khả năng cả ba cùng đúng hẹn?

### E3. Đọc phân phối
P50 = 10, P85 = 12, P95 = 13. Khách phạt nặng nếu trễ, hứa mấy? Đội tự đặt mục tiêu mấy? Vì sao không đặt cùng một số?

### E4. Lát cắt nào dọc?
(a) Thiết kế toàn bộ bảng. (b) Khách xem được danh sách đơn, chưa lọc. (c) Viết hết API. (d) Nhập một file CSV mẫu 10 dòng từ đầu tới báo cáo.

## 🟡 L2 — Apply

### E5. Dự báo của đội bạn
- [ ] Thay số trong [lab/](./lab/README.md) bằng 12 tuần thật. Ghi P50, P85.
- [ ] Bỏ tuần tệ nhất khỏi dữ liệu và chạy lại. Nêu lý do *không* nên bỏ nó.

<details><summary>💡 Hint</summary>Không có dữ liệu công ty thì đếm số commit hoặc số bài học bạn xong mỗi tuần trong weekly-log.</details>

### E6. Chia Project 1
Chia mốc M1 thành 6–8 lát cắt dọc, mỗi lát dưới 3 ngày.
- [ ] Lát đầu tiên đã chạy qua mọi thành phần.
- [ ] Rủi ro lớn nhất nằm trong ba lát đầu.

<details><summary>💡 Hint</summary>Bắt đầu bằng "một người dùng, một sản phẩm, không lỗi".</details>

### E7. Sổ rủi ro
Viết 5 rủi ro cho kế hoạch học 109 tuần của chính bạn.
- [ ] Mỗi cái có dấu hiệu sớm *đếm được* và một việc làm ngay tuần này.

<details><summary>💡 Hint</summary>"Mất động lực" chưa đủ. Dấu hiệu: hai tuần liền không có weekly-log.</details>

## 🔴 L3 — Deep

### E8. Màu xanh
```text
Dự án chuyển hệ kho, hạn 30/09 (bến thuê hệ cũ hết hợp đồng 15/10, gia hạn 90 triệu/tháng, báo trước 30 ngày)
Tuần     1   2   3   4   5   6   7   8   9  10
Còn lại 60  57  55  56  54  53  54  52  51  50
Xong     -   5   4   3   5   4   3   5   4   4
Trạng thái báo lên: xanh, xanh, …, xanh (10 tuần). Hôm nay: 08/08, còn 7 tuần.
Chưa bắt đầu: "đối chiếu dữ liệu tồn kho cũ", "chạy song song hai hệ". Ghi chú: "sẽ làm ở cuối".
```
1. Tính tốc độ làm, tốc độ phình. Với đà này thì khi nào xong?
2. Vì sao không ai thấy? Con số nào nên nằm trên báo cáo?
3. Hai việc chưa bắt đầu nguy hiểm thế nào?
4. Đưa ra ba lựa chọn có chi phí, và ngày cuối cùng còn quyết được.
5. Viết báo cáo 6 câu gửi ban giám đốc hôm nay.
- [ ] Báo cáo không đổ lỗi, có con số, có đề xuất, có ngày.

## 🏆 Challenge
Trong 8 tuần, ghi ước lượng P85 cho mọi việc của bạn và thời gian thật. Tính tỉ lệ kịp. Viết nửa trang: bạn lệch theo hướng nào, ở loại việc nào?

---
➡️ Đáp án: [solutions.md](./solutions.md)
