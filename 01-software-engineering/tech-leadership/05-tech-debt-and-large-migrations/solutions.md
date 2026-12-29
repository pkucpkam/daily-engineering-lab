# LEAD-05 · Đáp án — Nợ kỹ thuật và di trú hệ thống lớn

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Để. (b) Trả ngay. (c) Lên lịch có hạn chót, bất kể hotspot. (d) Giữ sạch, không phải làm gì.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) 4. (b) 1. (c) 5. (d) 2.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Vô hại hoặc bug, tùy luật làm tròn của nghiệp vụ: phải *hỏi*, vì nhân với triệu đơn là tiền thật. (b) Vô hại, chuẩn hóa. (c) Bug cũ: báo nghiệp vụ, tạm giữ nguyên hành vi để so tiếp, sửa riêng. (d) Bug mới, chặn chuyển.
</details>

### E4
<details><summary>Xem đáp án</summary>

Mỗi tháng tiết kiệm 6 ngày: khoảng 3,3 tháng. Khai tử sau 3 tháng thì lỗ: đừng dọn. Luôn hỏi tuổi thọ còn lại trước khi trả nợ.
</details>

### E5
<details><summary>Xem đáp án</summary>

Hai con số hay dùng: thời gian hoàn thành trung vị so với module khác; số sự cố hoặc commit sửa lỗi. Bẫy: file cấu hình, file sinh tự động, file dịch ngôn ngữ đứng đầu bảng vì hay đổi mà không phức tạp. Loại chúng ra.
</details>

### E6
<details><summary>Xem đáp án</summary>

Cặp *nên* đi cùng: class và test của nó. Cặp đáng ngờ: hai file ở hai module khác nhau luôn đổi cùng lúc, vì ranh giới đang cắt ngang một khái niệm.
</details>

### E7
<details><summary>Xem đáp án</summary>

Tự kiểm bằng ba câu: bị cắt ngân sách sau pha 2 thì còn lại gì? Ai làm pha 5? Trong lúc di trú, người khác có thêm được chỗ dùng mới không?
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Không có cơ sở cho "ba tháng". 71% trong 11 tháng là 6,5% mỗi tháng; 29% còn lại ở tốc độ đó là 4,5 tháng. Nhưng phần còn lại *khó hơn*, đội mất 2/5 người, và mỗi tháng hệ cũ thêm 6 thay đổi. Ước lượng hợp lý: 8–12 tháng, độ tin thấp.

**2.** Làm trọn gói, không người dùng nào trước khi xong. Để phần khó nhất ở cuối. Không đóng băng hay giới hạn thay đổi ở hệ cũ. Không có điều kiện dừng.

**3.** Tiếp tục: thêm 8–12 tháng, rủi ro cao, vẫn chưa có gì để kiểm. Dừng: mất 11 tháng công, giữ hệ cũ, nhưng ngừng chảy máu ngay. Đổi cách: dùng phần đã có cho loại hợp đồng chiếm 64% doanh thu, hệ cũ giữ phần còn lại; phải trả giá bằng việc hai hệ cùng chạy có kiểm soát và một lớp định tuyến.

Công đã bỏ ra không phải lý do để đi tiếp. So sánh chỉ nhìn từ hôm nay trở đi.

**4.**
- Ngày 1–15: đóng băng hệ cũ cho loại hợp đồng chuẩn; đặt bộ định tuyến theo loại hợp đồng; chạy bóng với yêu cầu thật, so kết quả.
- Ngày 16–45: sửa khác biệt; 5% hợp đồng chuẩn *mới* tạo ở hệ mới, đồng bộ ngược về hệ cũ. Có người dùng thật.
- Ngày 46–75: 25% → 100% hợp đồng chuẩn mới.
- Ngày 76–90: **xóa màn hình và API tạo hợp đồng chuẩn ở hệ cũ.** Đánh giá: phần tái ký, phạt có nên chuyển không, hay ở lại hệ cũ mãi?

Dữ liệu trước 2019: có thể chỉ cần xem, không cần sửa. Xuất ra kho chỉ đọc thay vì di trú.

**5.** Ví dụ: tới ngày 45 mà hơn 1% kết quả chạy bóng vẫn không giải thích được, hoặc chưa có hợp đồng thật nào ở hệ mới. Viết điều kiện này *trước khi* bắt đầu, có chữ ký người tài trợ; tới lúc đó rồi mới bàn thì ai cũng tìm được lý do để thêm một tháng.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Không sửa thì không phải trả lãi. Tìm bằng hotspot: số lần sửa nhân độ phức tạp, thêm thời gian hoàn thành và số sự cố.
2. Có số hiện tại, chi phí, lợi ích, điểm hòa vốn. Ví dụ: thay đổi về giá mất 5 ngày so với 2 ngày ở chỗ khác; dọn 15 ngày, hòa vốn sau khoảng 4 tháng.
3. Tri thức ẩn trong hệ cũ, mục tiêu luôn di chuyển, và không giao được gì để kiểm cho tới cuối.
4. Giảm rủi ro, mở đường, hàng loạt, chặn phát sinh, xóa. Pha xóa bị bỏ vì khó, ít được ghi nhận; hậu quả là nuôi hai hệ mãi mãi.
5. Chạy bóng, so kết quả hai bên, chuyển dần theo khách, đồng bộ ngược về hệ cũ; xác định trước điểm ngừng đồng bộ ngược là điểm không quay lại.
</details>
