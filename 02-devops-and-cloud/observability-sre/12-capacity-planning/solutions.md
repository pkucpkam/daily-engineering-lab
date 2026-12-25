# OBS-12 · Đáp án — Capacity planning

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

7,5 triệu × 0,7 ÷ 14.400 giây = 365 rps; × 2 = **~730 rps**.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) 120. (b) 500. (c) 16.
</details>

### E3
<details><summary>Xem đáp án</summary>

2.400 ÷ (260 × 0,6 = 156) = 15,4 → 16 → **18** cho chia đều 6/6/6. Mất một AZ: 12 × 260 = 3.120 > 2.400 ✓, ở 77%.
</details>

### E4
<details><summary>Xem đáp án</summary>

1,5; 3; 9. Sáu lần.
</details>

### E5
<details><summary>Xem đáp án</summary>

Với đa số app Spring + PostgreSQL, thứ gãy đầu là kết nối hoặc CPU của DB, không phải pod.
</details>

### E6
<details><summary>Xem đáp án</summary>

Trên một máy, các "pod" tranh nhau CPU của chính máy đó: kết quả gãy sớm là giả. Giới hạn CPU mỗi container và để dư cho DB và k6.
</details>

### E7
<details><summary>Xem đáp án</summary>

Thứ tự gợi ý: gợi ý sản phẩm → tìm kiếm nâng cao → ảnh lớn → lịch sử đơn → hàng chờ vào trang. Không bao giờ tắt: thanh toán của người đã ở bước cuối.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Một sản phẩm → cache hit gần tuyệt đối; DB nhỏ nằm trọn trong RAM; không có checkout (ghi, khóa, gọi đối tác); closed model tự giảm tải; không có retry; cache không lạnh sau deploy.
2. Staging: 6.000 × 0,2% = **12 qps**. Production: 3.800 × 29% = **1.100 qps**, gấp ~90 lần, mỗi truy vấn còn chậm hơn vì dữ liệu lớn.
3. Gọi U là request gốc, mỗi lần lỗi với xác suất 0,22, tối đa 3 lần thử lại: hệ số = 1 + 0,22 + 0,048 + 0,011 ≈ 1,28 → U ≈ **2.970 rps**. 830 rps là tự gây ra. (Lỗi thật không độc lập, nên đây là ước lượng.)
4. `ramping-arrival-rate`; ID phân bố lệch trên toàn bộ danh mục; 9% checkout với đối tác giả lập có độ trễ; dữ liệu cỡ thật; giai đoạn xóa cache giữa bài; client thử lại như app mobile; spike ×3 trong 10 giây.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Tải đỉnh, sức một pod tại SLO, mức dùng mục tiêu, số vùng/dự phòng.
2. rps × thời gian giữ kết nối.
3. Thời gian chờ tăng theo ρ/(1−ρ); cần chỗ cho dao động và phản ứng.
4. Sức một pod, hồi quy, rò, hành vi quá tải.
5. Nó quyết định phải hành động sớm bao lâu.
</details>
