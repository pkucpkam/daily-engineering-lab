# LEAD-07 · Đáp án — Tổ chức, Conway và chiến lược kỹ thuật

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Dòng giá trị. (b) Nền tảng. (c) Hỗ trợ. (d) Hệ phức tạp.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Nguyên tắc tốt: có cái giá, loại được phương án. (b) Mong muốn. (c) Hành động, thiếu lý do. (d) Nguyên tắc tốt: có công ty hợp lý chọn ngược lại.
</details>

### E3
<details><summary>Xem đáp án</summary>

Ba hệ gần như riêng, mỗi hệ có người dùng, sản phẩm, đơn hàng của mình, nối với nhau bằng vài API hoặc file. Dữ liệu khách hàng sẽ lệch giữa ba nơi. Không phải vì ai kém, mà vì hỏi đồng nghiệp bên cạnh rẻ hơn hỏi người lệch 6 múi giờ.
</details>

### E4
<details><summary>Xem đáp án</summary>

5/11 service có tối đa một người xử lý được; hai cái không ai. Đầu tiên: hai cái số 0, quyết ngay nhận, chuyển hay tắt. Rồi ghép cặp trực cho ba cái số 1. Đừng nhận thêm hệ nào cho tới khi xong.
</details>

### E5
<details><summary>Xem đáp án</summary>

Xem `lab/solutions/org.md`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Mẫu: "Tính năng trung vị mất 16 ngày, chỉ 4 ngày là viết code. 9 ngày chờ đội dữ liệu thêm cột và duyệt truy vấn. Ta không chậm vì viết chậm; ta chậm vì không tự đổi được dữ liệu của chính mình." Nếu người nghe không gật, chẩn đoán có thể đúng nhưng chưa phải nỗi đau của họ.
</details>

### E7
<details><summary>Xem đáp án</summary>

Mẫu: "Một DB PostgreSQL cho tới khi số đo chứng minh không đủ." Loại: thêm MongoDB cho danh mục, Elasticsearch từ ngày đầu. Chọn ngược lại đúng khi bài toán gốc là tìm kiếm trên hàng trăm triệu văn bản.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Đội nền tảng đang làm hai việc sai: xây công cụ không ai cần (6/9 gần như không dùng), và làm *hộ* việc lẽ ra tự phục vụ (62% của 210 ticket ≈ 130 mỗi tháng). Bằng chứng nó không giúp ai nhanh hơn: 11 ngày, không đổi sau 18 tháng.

**2.** Hàng chờ ngắn lại một thời gian, rồi dài ra khi có thêm đội. Chi phí tăng, 11 ngày vẫn thế. Thêm người vào quy trình làm hộ là đầu tư cho nút thắt.

**3.**
- "Đội sản phẩm không cần nói chuyện với ta để hoàn thành việc thường ngày." Loại: ticket cấp quyền, tạo DB.
- "Không xây gì khi chưa có hai đội cam kết dùng." Loại: 6 công cụ hiện có, và danh sách tự nghĩ ra.
- "Thành công đo bằng thời gian của đội sản phẩm." Loại: báo cáo số công cụ đã phát hành.

**4.**
- Tuần 1–2: ngồi cùng hai đội sản phẩm, ghi 11 ngày đó đi đâu. **Dừng** phát triển 6 công cụ ít dùng.
- Tuần 3–8: tự phục vụ cho "cấp quyền" và "tạo DB" (yêu cầu bằng PR, duyệt theo luật, tự áp dụng). Mục tiêu: ticket 210 → dưới 90.
- Tuần 9–12: gỡ nút thắt lớn nhất tìm được ở tuần 1–2. Khai tử công cụ 0 người dùng. Mục tiêu: 11 → 8 ngày ở hai đội thử.
- Sau đó xem lại cỡ đội; có thể chuyển vài người sang đội sản phẩm. Nói điều này *thẳng thắn từ đầu* thay vì để thành tin đồn.

**5.** "Pipeline là thứ duy nhất cả bảy đội cùng dùng, và nó do anh dựng. Tôi muốn hiểu vì sao cái đó thành công còn mấy cái sau thì chưa. Tôi thấy đội đang chìm trong 130 ticket cấp quyền mỗi tháng; nếu những ticket đó biến mất, anh muốn đội làm gì đầu tiên?" Bắt đầu bằng thành công thật, rồi mời họ dẫn dắt phần thay đổi.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Hệ thống sao chép cấu trúc giao tiếp của tổ chức. Chia theo tầng thì mỗi tính năng vẫn cắt qua mọi đội, nên vẫn phải chờ nhau.
2. Lượng thứ một đội hiểu đủ sâu để vận hành và cải tiến. Hỏi: nó hỏng lúc 2 giờ sáng thì bao nhiêu người xử lý được?
3. Tốt: đội khác tự dùng được mà không cần nói chuyện. Nút thắt: mọi thứ qua ticket và chờ.
4. Chẩn đoán, nguyên tắc dẫn đường, hành động ăn khớp. Nguyên tắc có giá trị khi người hợp lý có thể chọn ngược lại, tức là nó loại được phương án.
5. Có đội nhận kèm thời gian học, chuyển chức năng sang hệ khác, hoặc tắt; kèm hạn chót.
</details>
