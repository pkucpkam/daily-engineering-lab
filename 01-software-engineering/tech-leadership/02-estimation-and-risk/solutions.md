# LEAD-02 · Đáp án — Ước lượng, dự báo và quản lý rủi ro dự án

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Mục tiêu. (b) Ước lượng, có giả định. (c) Cam kết. (d) Một ước lượng tệ: không khoảng, không giả định, và người nghe sẽ hiểu là cam kết.
</details>

### E2
<details><summary>Xem đáp án</summary>

0,85³ ≈ 61%. Đây là lý do dự án nhiều nhánh phụ thuộc trễ thường xuyên dù từng nhánh "gần như chắc chắn".
</details>

### E3
<details><summary>Xem đáp án</summary>

Hứa 13 (P95), hoặc hơn nếu mức phạt rất lớn. Mục tiêu nội bộ khoảng 10. Đặt mục tiêu bằng 13 thì việc giãn ra cho đủ 13 và không còn khoảng đệm cho bất ngờ.
</details>

### E4
<details><summary>Xem đáp án</summary>

(b) và (d). (a), (c) là lát ngang: xong rồi vẫn chưa ai dùng được, và chưa biết sai ở đâu.
</details>

### E5
<details><summary>Xem đáp án</summary>

Không bỏ tuần tệ nhất: nghỉ lễ, sự cố, người ốm sẽ còn xảy ra. Bỏ nó là đưa lạc quan trở lại dữ liệu. Chỉ bỏ khi nguyên nhân *chắc chắn* không lặp lại, và ghi rõ là đã bỏ.
</details>

### E6
<details><summary>Xem đáp án</summary>

Ví dụ lát đầu: `POST /orders` với một sản phẩm cố định, ghi PostgreSQL, chạy trong Compose, có một test trong CI. Lát hai: trừ tồn kho khi 50 người cùng đặt, vì đó là rủi ro lớn nhất. Màn hình đẹp để cuối.
</details>

### E7
<details><summary>Xem đáp án</summary>

Mẫu: "Kẹt lab vì máy thiếu công cụ" · khả năng cao · mất cả buổi cuối tuần · dấu hiệu: `mvn -v` không chạy · việc tuần này: cài đủ theo mục 3 của STUDY-PLAN.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Xong 37 việc trong 9 tuần ≈ 4,1 mỗi tuần. Còn lại giảm 60 → 50, tức 10; vậy phạm vi tăng 27 việc, 3 mỗi tuần. Tốc độ ròng ≈ 1,1 mỗi tuần: còn 50 việc là khoảng **45 tuần**. Ngay cả khi phạm vi đóng băng hôm nay: 50 / 4,1 ≈ 12 tuần, khoảng cuối tháng 10. Hạn 30/09 không thể đạt.

**2.** Báo cáo đếm việc *đã xong*, và tuần nào cũng xong 4 việc nên trông khỏe. Cần: số việc còn lại, số việc thêm vào, ngày xong dự báo P50/P85.

**3.** Cả hai nằm trên đường bắt buộc, chưa ai biết cỡ, và là nơi lộ ra sai lệch dữ liệu. Chạy song song còn cần *thời gian lịch* (ít nhất một kỳ kiểm kê), thêm người không rút ngắn được.

**4.** (a) Gia hạn hệ cũ 2 tháng, 180 triệu, giữ phạm vi. (b) Đóng băng và cắt phạm vi còn phần kho chính, chuyển giữa tháng 10, các báo cáo phụ làm sau; vẫn nên gia hạn 1 tháng làm lưới an toàn, 90 triệu. (c) Giữ 30/09: bỏ đối chiếu và chạy song song, rủi ro sai tồn kho không có đường lùi; không đề nghị. Phải báo gia hạn trước 15/09, nên ngày cuối để quyết nên là **đầu tháng 9**, và đo lại tốc độ trong ba tuần tới giúp quyết tốt hơn.

**5.** "Dự án chuyển kho sẽ không kịp 30/09. Mười tuần qua đội xong khoảng 4 việc mỗi tuần, nhưng phát sinh 3 việc mới mỗi tuần, nên còn 50 việc; các báo cáo trước chỉ nêu số việc đã xong và không cho thấy điều này. Hai phần quan trọng nhất, đối chiếu tồn kho và chạy song song, chưa bắt đầu. Tôi đề nghị dừng nhận việc mới từ hôm nay, bắt đầu đối chiếu dữ liệu ngay tuần này, và chuẩn bị gia hạn hệ cũ một tháng, 90 triệu. Hạn báo gia hạn là 15/09; tôi sẽ gửi dự báo cập nhật vào 29/08 để ban giám đốc quyết trước 05/09. Tôi cần anh Minh đồng ý danh sách cắt giảm trong tuần này."
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Ước lượng: dự đoán có xác suất của người làm. Mục tiêu: mong muốn của kinh doanh. Cam kết: thỏa thuận hai bên về việc giao gì, khi nào.
2. Trung bình gần với điểm giữa của phân phối, nên nửa số lần vượt; đuôi dài bên phải và phạm vi phình làm nó tệ hơn.
3. Bốc ngẫu nhiên các tuần trong quá khứ tới khi hết việc, lặp nhiều lần, đọc phân vị. Không dùng được khi đội, loại việc hoặc cỡ việc đã thay đổi nhiều.
4. Giữ nguyên ước lượng, đưa ra phạm vi giao được trong 8 tuần với xác suất 85%, và hỏi phần nào quan trọng nhất.
5. Việc còn lại không giảm; "90%" nhiều tuần liền; phần tích hợp hoặc rủi ro bị dời về cuối.
</details>
