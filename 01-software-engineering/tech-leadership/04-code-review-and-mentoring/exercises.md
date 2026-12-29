# LEAD-04 · Bài tập — Code review có chiều sâu và kèm người khác

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Người hay máy?
(a) Thiếu dấu cách. (b) Trừ kho không an toàn khi đồng thời. (c) Biến không dùng. (d) Tính năng này trùng với một service có sẵn. (e) Thư viện có CVE. (f) Thông báo lỗi khách không hiểu.

### E2. Gắn mức độ
`Chặn`, `Hỏi` hay `Nhỏ`? (a) Log in ra số thẻ. (b) Hàm 45 dòng. (c) Không hiểu vì sao timeout là 7 giây. (d) Migration xóa cột mà bản đang chạy còn đọc.

### E3. Viết lại
"Code này không ai maintain nổi." Viết lại đủ ba phần (tự giả định chi tiết).

### E4. Mức tự chủ nào?
(a) Thực tập sinh, lần đầu viết migration. (b) Người đó, lần thứ năm. (c) Senior mới vào, lần đầu trực hệ của bạn.

## 🟡 L2 — Apply

### E5. Review PR
Làm [lab/](./lab/README.md).
- [ ] Tìm được ít nhất 5/7 vấn đề, xếp đúng hai cái nặng nhất lên đầu.
- [ ] Không quá ba nhận xét về hình thức.

<details><summary>💡 Hint</summary>Đi hết sáu câu ở §3.2 trước khi viết chữ nào.</details>

### E6. Checklist của đội
Lấy 10 bug production gần nhất (hoặc 24 incident lab trong repo này). Review có thể bắt được bao nhiêu, bằng câu hỏi nào?
- [ ] Ra được tối đa 6 câu hỏi, mỗi câu gắn với ít nhất một sự cố.

<details><summary>💡 Hint</summary>Bỏ câu nào không có sự cố đứng sau.</details>

### E7. Kế hoạch kèm người
Viết kế hoạch 6 tuần cho một người (thật hoặc tưởng tượng) muốn tự phụ trách một service.
- [ ] Mỗi tuần có một việc thật, mức tự chủ tăng dần, và cách biết là đã đạt.

<details><summary>💡 Hint</summary>Đi từ cuối: tuần 6 họ tự làm được gì mà không cần hỏi?</details>

## 🔴 L3 — Deep

### E8. Người review bận nhất
```text
Đội 9 người. 30 ngày: 164 PR. An duyệt 118 (72%).
Thời gian tới phản hồi đầu: trung vị 19 giờ, p90 3,5 ngày. Kích thước trung vị 610 dòng.
Phân loại 200 nhận xét của An: 58% định dạng/tên, 24% "sao không làm kiểu X", 13% lỗi thật, 5% khen.
Hai người mới: "Em gộp luôn, đằng nào cũng chờ." Một người giỏi vừa xin chuyển đội.
Bug production: 7, trong đó 5 về đồng thời và migration. An đã duyệt cả 5.
```
1. Vẽ vòng nhân quả nối kích thước, thời gian chờ và bug.
2. An giỏi và làm việc chăm nhất đội. Vậy vấn đề nằm ở đâu?
3. Kế hoạch 30 ngày: ba thay đổi, theo thứ tự, mỗi cái có con số.
4. Bạn nói chuyện với An thế nào? Viết 5–6 câu.
- [ ] An ra khỏi cuộc nói chuyện với một vai trò *lớn hơn*, không phải bị bớt việc.

## 🏆 Challenge
Xin làm người review thứ hai cho một vùng code bạn chưa biết, trong 4 tuần. Ghi lại: câu hỏi ngây thơ nào của bạn hóa ra tìm được lỗi?

---
➡️ Đáp án: [solutions.md](./solutions.md)
