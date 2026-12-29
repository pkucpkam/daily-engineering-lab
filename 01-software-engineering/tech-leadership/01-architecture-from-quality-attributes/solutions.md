# LEAD-01 · Đáp án — Kiến trúc bắt đầu từ thuộc tính chất lượng

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Ví dụ: (a) 300 người tìm cùng lúc trong giờ làm việc trên 2 triệu sản phẩm; kết quả hiện với p95 dưới 500 ms. (b) Lập trình viên sửa luật giảm giá; toàn bộ test của module chạy dưới 60 giây trên máy cá nhân, không cần DB. (c) Primary mất ổ đĩa lúc cao điểm; không mất đơn nào đã trả "thành công", chạy lại trong 5 phút.

Sai phổ biến: "nhanh dưới 1 giây" thiếu tải và phân vị; "không mất dữ liệu" không nói dữ liệu *nào* và mất trong tình huống nào.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) 0,05% × 43.200 = 21,6 phút. (b) 0,999³ ≈ 99,70%. (c) Khoảng 99,975%: chia ngân sách hỏng cho bốn.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Đánh đổi: độ tươi và tải DB. (b) Đánh đổi: song song hơn, nhưng nhiều file mở hơn và khó giảm về sau. (c) Đánh đổi. (d) Đánh đổi: bảo mật và khả năng tìm kiếm. Điểm chỉ nhạy cảm mà không đánh đổi khá hiếm; nếu bạn tìm được, đó là cải tiến miễn phí, làm ngay.
</details>

### E4
<details><summary>Xem đáp án</summary>

Dễ → khó: feature flag, tên class, thư viện JSON, khóa chia dữ liệu và format sự kiện (hai cái cuối tùy tình huống). Format công khai khó vì cần sáu đội cùng đổi; khóa chia khó vì phải di chuyển toàn bộ dữ liệu.
</details>

### E5
<details><summary>Xem đáp án</summary>

Ví dụ câu kết luận: "Trong một tháng bình thường, khách sẽ không đặt được hàng khoảng hai giờ, và phần lớn không do phần mềm của chúng ta mà do ta phải chờ hai dịch vụ bên ngoài."
</details>

### E6
<details><summary>Xem đáp án</summary>

Rủi ro không kỹ thuật hay gặp: chỉ một người biết cách khôi phục DB; hợp đồng với nhà cung cấp hết hạn; tháng 11 cấm deploy mà dự án cần deploy. Rủi ro "có thể chậm" không dùng được: ghi rõ chậm ở đâu, khi nào, hậu quả gì.
</details>

### E7
<details><summary>Xem đáp án</summary>

Kiểm chất lượng bằng câu hỏi: người vi phạm có biết *vì sao* luật tồn tại từ thông báo lỗi không? "orders không được import inventory (ADR-012: hai module sẽ tách service). Dùng StockReservedEvent" tốt hơn nhiều so với "Architecture violation".
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** 4,3 phút mỗi tháng. Năm qua: 410 / 525.600 phút ≈ 99,92%.

**2.** Cổng thanh toán 99,9% nằm trong chuỗi đồng bộ: riêng nó được phép hỏng 43 phút mỗi tháng, gấp mười lần ngân sách. Email 99,5% còn tệ hơn. Thêm nữa, một lần chuyển DB bằng tay 25 phút tiêu hết ngân sách sáu tháng.

**3.** Theo sự cố, nhưng nên hỏi thêm số phút của từng loại vì đề chỉ cho tổng:
- Email sang bất đồng bộ: vài ngày công, bỏ hẳn một phụ thuộc 99,5%.
- Deploy từng phần kèm tự rollback: 4/9 sự cố, vài tuần công.
- Chuyển DB tự động và diễn tập: 2/9 sự cố, mỗi lần nhiều phút.
- Cổng thanh toán: cho phép "nhận đơn, thanh toán sau" hoặc cổng thứ hai. Giá trị lớn nhưng đổi nghiệp vụ, nên cần kinh doanh quyết.

**4.** Cam kết cho phần mình kiểm soát: "nhận đơn hàng", đo tại cửa của ta, theo tỉ lệ request thành công trong tháng; nêu rõ sự cố của ngân hàng được tính thế nào; loại trừ bảo trì có báo trước. Bắt đầu 99,9%, tăng khi có số liệu hai quý.

**5.** "Năm ngoái hệ thống ngừng tổng cộng gần 7 giờ. 99,99% cho phép khoảng 52 phút cả năm. Hiện ta phụ thuộc cổng thanh toán, và riêng họ được phép ngừng gần 9 giờ mỗi năm, nên ký con số này gần như chắc chắn bị phạt 20 triệu trong nhiều tháng. Tôi đề nghị ký 99,9% ngay bây giờ, hoặc ký 99,95% cho riêng việc *nhận đơn* sau ba tháng cải tiến với khoảng N ngày công. Anh/chị chọn hướng nào để tôi chuẩn bị phần còn lại?"
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Nguồn, sự kiện, bộ phận, hoàn cảnh, phản ứng, thước đo. Ví dụ: một máy DB chết giờ cao điểm, đặt hàng chạy lại trong 60 giây, không mất đơn đã xác nhận.
2. Nhạy cảm: ảnh hưởng mạnh tới một thuộc tính. Đánh đổi: kéo hai thuộc tính ngược hướng, như nhân bản đồng bộ tăng độ bền và tăng độ trễ.
3. Khoảng 99,5%. Bớt thành phần phải cùng sống, bằng cách chuyển việc phụ sang bất đồng bộ.
4. Vì nguyên nhân chung (deploy, cấu hình, DB dùng chung) đánh sập mọi bản; phần đó không giảm khi thêm bản.
5. Kiểm tra tự động cho một thuộc tính kiến trúc. Ví dụ load test mỗi đêm so p99 với ngưỡng, hoặc diễn tập khôi phục có đo giờ.
</details>
