# LEAD-05 · Bài tập — Nợ kỹ thuật và di trú hệ thống lớn

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Trả hay để?
(a) Class 4.000 dòng, sửa 1 lần trong 3 năm. (b) Class 600 dòng, 45 lần sửa trong 6 tháng. (c) Framework hết vá bảo mật trong 5 tháng. (d) Module 200 dòng, sạch, sửa hằng tuần.

### E2. Pha nào?
(a) Build đỏ khi có code mới dùng thư viện cũ. (b) Thử với khách có dữ liệu phức tạp nhất. (c) Tắt server cũ. (d) Viết script tự sửa 80% trường hợp.

### E3. Phân loại khác biệt
So hệ cũ và mới: (a) `10.005` với `10.01`. (b) Danh sách cùng phần tử khác thứ tự. (c) Hệ cũ tính thuế hai lần cho một loại hàng hiếm. (d) Hệ mới trả lỗi 500 cho 0,1% đơn.

### E4. Điểm hòa vốn
Dọn mất 20 ngày công. Mỗi thay đổi sau đó nhanh hơn 1,5 ngày. Mỗi tháng có 4 thay đổi. Hòa vốn khi nào? Module bị khai tử sau 3 tháng thì sao?

## 🟡 L2 — Apply

### E5. Bản sao kê nợ
- [ ] Chạy [lab/](./lab/README.md) trên một repo bạn làm, ghi 5 điểm nóng.
- [ ] Với điểm nóng số một: hai con số chứng minh nó tốn kém, ngoài điểm của lab.

<details><summary>💡 Hint</summary>`git log --oneline --grep="fix" -- <file> | wc -l` cho số commit sửa lỗi, nếu đội viết message đều.</details>

### E6. File đổi cùng nhau
Mở rộng lab: in 10 cặp file hay nằm trong cùng một commit nhất.
- [ ] Bỏ commit trên 30 file. Chỉ ra một cặp đáng lẽ không nên dính nhau.

<details><summary>💡 Hint</summary>`git log --name-only --pretty=format:--` cho ranh giới giữa các commit.</details>

### E7. Kế hoạch năm pha
Chọn một di trú thật (nâng JDK, đổi thư viện log, tách bảng). Viết bảng năm pha.
- [ ] Mỗi pha có tiêu chí xong đếm được và đường lùi.
- [ ] Đánh dấu điểm không quay lại.

<details><summary>💡 Hint</summary>Trường hợp khó nhất là gì? Nó phải nằm ở pha 1.</details>

## 🔴 L3 — Deep

### E8. Tháng thứ 11
```text
Viết lại hệ hợp đồng. Dự kiến 9 tháng, 5 người. Hôm nay: tháng 11.
Hệ mới: 71% tính năng, 0 người dùng thật. Hệ cũ: vẫn nhận 6 thay đổi/tháng, mỗi cái phải làm hai lần.
Phần chưa làm: tái ký hợp đồng, tính phạt trễ hạn, dữ liệu trước 2019 ("để cuối vì phức tạp").
Kinh doanh: "Bao giờ xong?" Đội: "Ba tháng nữa." (tháng 8 cũng nói ba tháng nữa)
Hai người đã nghỉ. 64% doanh thu đi qua đúng một loại: hợp đồng mới, bản chuẩn.
```
1. Dự báo thật là bao lâu? Dựa vào đâu?
2. Kể bốn quyết định sai ban đầu, theo §3.4 và §3.5.
3. Ba lựa chọn: tiếp tục, dừng, đổi cách. Cái giá của mỗi cái?
4. Viết kế hoạch 90 ngày cho hướng "đổi cách", trong đó có người dùng thật trước ngày 45.
5. Điều kiện nào thì bạn đề nghị dừng hẳn và bỏ hệ mới?
- [ ] Kế hoạch có một phần của hệ cũ bị *tắt* trong 90 ngày.

## 🏆 Challenge
Tìm một thứ không ai dùng trong hệ của bạn (endpoint, bảng, job) bằng log, thông báo, tắt, chờ, xóa. Ghi lại ai phản đối và vì sao.

---
➡️ Đáp án: [solutions.md](./solutions.md)
