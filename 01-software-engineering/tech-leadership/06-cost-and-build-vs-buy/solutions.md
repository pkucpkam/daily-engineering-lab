# LEAD-06 · Đáp án — Chi phí, ROI và quyết định tự làm hay mua

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Người vận hành và trực, giám sát, nâng phiên bản, 3 máy cho mỗi môi trường, đào tạo, cấu hình bảo mật, và công của mọi đội phải học cách dùng nó đúng. "Ba ngày" là thời gian có một cụm chạy được, không phải một cụm *dựa vào được*.
</details>

### E2
<details><summary>Xem đáp án</summary>

200 đ → 250 đ mỗi đơn: xấu đi 25%. Hỏi: phần nào tăng (máy, log, truyền dữ liệu)? Tăng từ ngày nào, trùng deploy nào? Có thứ gì là đầu tư một lần không?
</details>

### E3
<details><summary>Xem đáp án</summary>

Lõi: (a), (d). Phụ trợ: (b), (c), (e). (b) còn có yêu cầu pháp lý thay đổi thường xuyên: thêm một lý do để mua.
</details>

### E4
<details><summary>Xem đáp án</summary>

Chọn B: từ hôm nay 250 so với 300. 600 đã mất trong cả hai trường hợp, không tham gia so sánh. Nó chỉ hữu ích cho câu hỏi khác: vì sao ta ước lượng sai?
</details>

### E5
<details><summary>Xem đáp án</summary>

Tự làm: 6x + 36(0,5x + 5) = 24x + 180. Mua: x + 36(0,1x + 45) = 4,6x + 1.620. Bằng nhau khi 19,4x = 1.440, **x ≈ 74 triệu**. Khớp với bảng: ở 60 tự làm rẻ hơn, ở 80 thì mua rẻ hơn.

Phí tăng 15% mỗi năm: 45, 51,75, 59,5 mỗi tháng → tổng phí 3 năm 1.875 thay vì 1.620. Điểm bằng nhau lên khoảng 87 triệu, nên dòng "tháng công 80" đảo sang tự làm.
</details>

### E6
<details><summary>Xem đáp án</summary>

Thứ hay thiếu trong file xuất: lịch sử thay đổi, tệp đính kèm, quyền, liên kết giữa các mục. "Có nút Export" khác với "nhập lại được ở nơi khác".
</details>

### E7
<details><summary>Xem đáp án</summary>

Tự kiểm: người phản đối đọc xong có thấy lý do của họ được nhắc tới không? Dòng "Kết luận đổi nếu" có phải là thứ *quan sát được* không?
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** 3 tỉ / 60 tháng = 50; chỗ đặt 45; hai người 90: **185 triệu/tháng**. Nghe như tiết kiệm 235. Bỏ sót: DB quản lý phải thay bằng gì và ai lo backup, chuyển dự phòng; công di trú; hai địa điểm nếu muốn chịu lỗi (gấp đôi máy và chỗ đặt); đường truyền; thay ổ hỏng; hai người không trực đủ 24/7. Và **đỉnh gấp 9 lần**: máy 3 tỉ tính cho mức thường hay mức đỉnh?

**2.** Giả định thận trọng: môi trường thử chỉ chạy giờ làm việc (khoảng 50/168 giờ) tiết kiệm ~40; chỉnh cỡ máy từ 14% lên khoảng 40% trên phần 150 còn lại, giảm khoảng một nửa: ~75; log giảm lưu trữ và mức chi tiết: ~20; cam kết dài hạn cho phần nền còn lại, khoảng 25% của ~75: ~19. Tổng khoảng 150, còn **~270 triệu/tháng**. Đây là ước lượng; phần chỉnh cỡ phải thử từng service vì 14% là trung bình, có service chạm đỉnh.

**3.** 270 so với 185 cộng các phần bỏ sót. Chỉ riêng một địa điểm thứ hai (50 + 45) đã là 280. Không có khoản tiết kiệm rõ ràng, mà thêm rủi ro và mất vài tháng của đội. Chưa rời.

**4.** Họ có tải ổn định, bạn có đỉnh gấp 9; họ có đội vận hành phần cứng sẵn; quy mô của họ lớn hơn nhiều nên chi phí cố định chia nhỏ ra được.

**5.** "Chưa nên rời cloud. Phương án mua máy trông rẻ hơn 235 triệu mỗi tháng, nhưng chưa tính địa điểm dự phòng, thay thế DB được quản lý, và 4 ngày cao điểm gấp 9 lần. Ngay trong cloud hiện tại ta đang dùng 14% công suất; tôi ước cắt được khoảng 150 triệu mỗi tháng trong 60 ngày, không đổi kiến trúc. Tôi đề nghị làm việc đó trước, báo số thật vào ngày 60. Tôi sẽ đổi ý nếu sau tối ưu phần nền ổn định vẫn trên khoảng 400 triệu mỗi tháng, hoặc có yêu cầu bắt buộc về nơi đặt dữ liệu."
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Làm ra, nuôi, hạ tầng, phí, cơ hội, rời đi. Hay quên nhất: công nuôi hằng tháng và chi phí rời đi.
2. Tổng tăng có thể do kinh doanh tăng; chi phí mỗi đơn mới cho biết hiệu quả tốt lên hay xấu đi.
3. Đổi từng giả định trong khoảng hợp lý để xem cái nào làm kết luận đảo chiều. Kết luận thành "A tốt hơn nếu…", kèm điều cần kiểm.
4. Khi nó tạo ra khác biệt mà khách nhận ra, hoặc không sản phẩm nào đáp ứng phần quan trọng với giá chấp nhận được.
5. Xuất được dữ liệu bằng định dạng mở (đã thử), giới hạn tăng giá khi gia hạn, thời gian giữ dữ liệu và báo trước khi khai tử.
</details>
