# OBS-07 · Đáp án — SLI, SLO, error budget

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Tốt: đơn thành công trong 2 giây; báo cáo trước 6:00. Còn lại là nguyên nhân tiềm tàng, không phải trải nghiệm.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) 40.320 phút × 0,05% = **20,2 phút**. (b) **20.000**. (c) tương đương 7,5 phút hỏng hoàn toàn → **37%**.
</details>

### E3
<details><summary>Xem đáp án</summary>

≈ **99,39%**; đối tác chi phối. Nâng: đối tác dự phòng (hai cái 99,5% độc lập → 99,9975%), hoặc nhận đơn trước, thanh toán sau qua hàng đợi.
</details>

### E4
<details><summary>Xem đáp án</summary>

400, 401, 404, 409: hợp lệ và tốt. 429: tốt nếu khách lạm dụng, xấu nếu do mình thiếu sức. Bẫy: deploy đổi định dạng làm mọi khách nhận 400; SLO vẫn xanh. Thêm cảnh báo riêng khi tỉ lệ 4xx tăng đột ngột.
</details>

### E5
<details><summary>Xem đáp án</summary>

Ví dụ: "Trong 28 ngày bất kỳ, 99,9% yêu cầu đặt hàng được xử lý mà không gặp lỗi hệ thống, và 95% trả lời trong 300 ms."
</details>

### E6
<details><summary>Xem đáp án</summary>

Kiểm tra bằng một câu: "Thứ Tư tới ngân sách hết, sáng thứ Năm ai làm gì khác đi?" Không trả lời được thì chính sách chưa đủ.
</details>

### E7
<details><summary>Xem đáp án</summary>

% hóa đơn được gửi trong 10 phút kể từ khi đơn hoàn tất; đo từ *thời điểm tạo đơn* tới lúc gửi xong, không phải thời gian xử lý của consumer (lag sẽ bị giấu).
</details>

### E8
<details><summary>Xem đáp án</summary>

1. (a) lỗi ngoài tầm nhìn; (b) không có SLI latency; (c) lỗi được đếm là tốt; (d) mẫu số phình bởi request luôn tốt.
2. 0,03% ÷ 38% ≈ **0,08%**; vẫn "xanh" nhưng gần gấp ba, và chưa kể (a), (c).
3. Đo tại ALB: `/checkout*`, tốt = không 5xx **và** < 2 giây; loại `/health`; app xuất counter `checkout_completed_total{outcome}` để tính (c), hoặc sửa API trả đúng mã. SLI bậc trên: tỉ lệ hoàn tất / bắt đầu thanh toán.
4. Đưa ba con số cạnh nhau: SLO cũ, SLO mới, tỉ lệ hoàn tất; chỉ ra số cũ không giải thích được doanh thu mất, số mới thì có. "Hệ không tệ đi; ta bắt đầu nhìn thấy."
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Số đo; mục tiêu nội bộ, đổi ưu tiên; hợp đồng, đền bù.
2. 43,2 phút/30 ngày; 5.000 request.
3. Để có thời gian phản ứng trước khi đền tiền.
4. Ngưỡng, hành động, ngoại lệ, người quyết định.
5. SLI đo sai thứ hoặc đo sai chỗ.
</details>
