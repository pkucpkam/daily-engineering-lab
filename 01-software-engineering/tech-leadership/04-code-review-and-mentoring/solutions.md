# LEAD-04 · Đáp án — Code review có chiều sâu và kèm người khác

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Máy: (a), (c), (e). Người: (b), (d), (f). Công cụ phân tích bắt được *một phần* lỗi đồng thời, không bắt được loại nằm giữa ứng dụng và DB.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Chặn. (b) Nhỏ, hoặc không nói gì nếu đọc vẫn hiểu. (c) Hỏi, và đề nghị ghi lý do vào code. (d) Chặn: hỏng ngay lúc deploy.
</details>

### E3
<details><summary>Xem đáp án</summary>

"**Hỏi:** `process()` hiện vừa đọc file, vừa tính, vừa gửi email. Khi email lỗi ta phải chạy lại cả phần tính, và tôi không thấy cách test riêng phần tính. Bạn thấy tách phần tính ra trước có được không? Phần còn lại để PR sau."
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) 1–2. (b) 3–4. (c) 2 cho việc trực dù họ là senior: mức theo *loại việc và bối cảnh*, không theo chức danh.
</details>

### E5
<details><summary>Xem đáp án</summary>

Xem `lab/solutions/review.md`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Ví dụ: "Cùng một yêu cầu tới hai lần, hoặc hai yêu cầu cùng lúc?" ← INC-15, INC-03. "Lỗi giữa chừng thì connection có được trả không?" ← INC-12. "Lệnh DDL này chờ khóa thì sao?" ← INC-23. "Phụ thuộc vào múi giờ hay cấu hình của máy?" ← INC-24. "Có timeout không, và ngắn hơn bên gọi không?" ← INC-05. Checklist 40 mục thì không ai dùng.
</details>

### E7
<details><summary>Xem đáp án</summary>

Mẫu: T1 vẽ lại luồng chính và giải thích cho bạn. T2 sửa hai bug nhỏ, tự deploy có người ngồi cạnh. T3 thiết kế nửa trang cho một tính năng nhỏ, bàn 15 phút, tự làm. T4 trực cùng, họ cầm bàn phím. T5 trực chính, bạn dự phòng. T6 tự viết một cải tiến và trình bày với đội. Đạt: ba lần xử lý cảnh báo mà không phải hỏi, và runbook có phần do họ viết.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Chờ lâu → gộp PR → PR to → An đọc lướt → nhận xét thứ dễ thấy (hình thức) → bug khó lọt qua → An thấy phải kiểm kỹ hơn, ôm thêm → chờ lâu hơn.

**2.** Ở hệ thống: 72% dồn vào một người, việc máy làm được lại dùng người, và không ai khác được luyện. 13% lỗi thật cho thấy An *tìm được* khi có thời gian.

**3.**
- Tuần 1: formatter và phân tích tĩnh chạy trong CI. Mục tiêu: nhận xét hình thức từ 58% xuống dưới 10%.
- Tuần 1–2: giới hạn mềm 300 dòng và cam kết phản hồi trong 4 giờ làm việc, xoay vòng người trực review. Mục tiêu: trung vị dưới 5 giờ, kích thước dưới 300.
- Tuần 2–4: hai người đồng duyệt cho mỗi vùng code; An ngồi cùng họ ở các PR có đồng thời và migration. Mục tiêu: An dưới 35%, và không PR loại đó nào chỉ có một người đọc.

**4.** "Năm bug vừa rồi đều là loại khó, về đồng thời và migration, loại mà trong đội anh hiểu rõ nhất. Tôi xem lại thì hơn nửa thời gian review của anh đang đi vào định dạng, thứ máy làm được. Tôi muốn giải phóng phần đó cho anh. Đổi lại, tôi nhờ anh dạy Mai và Quang cách nhìn ra loại bug này, để đội có ba người như vậy thay vì một. Theo anh nên bắt đầu từ PR nào? Và có gì trong cách này làm anh lo không?"

Tránh: "Anh đang là nút thắt." Đúng về số liệu, nhưng biến người chăm nhất thành thủ phạm.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Mục đích, thiết kế, đúng đắn, an toàn, test, vận hành, dễ đọc. Sai ở thiết kế thì dừng và nói chuyện, đừng nhận xét từng dòng.
2. Mức độ, hậu quả cụ thể, hướng sửa. Không ghi mức thì người viết không biết cái gì bắt buộc, và sửa hết hoặc bỏ qua hết.
3. Chờ lâu làm người ta gộp thay đổi, PR to hơn, review hời hợt hơn, lỗi lọt nhiều hơn.
4. Code trông tự tin dù sai: người mở PR phải giải thích được, kiểm API có thật, và đọc kỹ test vì chúng có thể chỉ xác nhận hành vi hiện tại.
5. Hỏi khi họ đủ kiến thức nền và có thời gian. Trả lời thẳng khi thiếu nền hoặc đang có sự cố, rồi giải thích sau.
</details>
