# SEC-06 · Đáp án — Threat modeling

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

T; R; I; D; E (qua S/T); S.
</details>

### E2
<details><summary>Xem đáp án</summary>

Người dùng → web; hệ của mình → nhà cung cấp email; hộp thư (ngoài tầm kiểm soát) → web. Kho: bảng token đặt lại (lưu hash, không lưu token), log (đừng log URL có token).
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) không (chỉ quét dependency). (b) có: ranh giới mới, link có thể bị chuyển tiếp. (c) không, trừ khi hiển thị cho admin (XSS lưu trữ): một câu hỏi là đủ. (d) có.
</details>

### E4
<details><summary>Xem đáp án</summary>

Giảm: mã hóa mức cột, phân quyền, nhật ký truy cập. Loại bỏ: chỉ lưu "đã xác minh" + ngày. Chuyển: dịch vụ eKYC giữ. Chấp nhận: có tên, và thường *không* chấp nhận được vì luật bảo vệ dữ liệu cá nhân.
</details>

### E5
<details><summary>Xem đáp án</summary>

Kiểm nhanh: có mối đe dọa nào về *người trong* và về *tin cậy giữa service* không? Hai nhóm này hay thiếu.
</details>

### E6
<details><summary>Xem đáp án</summary>

Dò tài khoản: trả lời giống nhau cho email có/không tồn tại, thời gian như nhau. Token: ngẫu nhiên 256 bit, một lần, 15 phút, hủy khi đổi mật khẩu. Host header: dựng link từ cấu hình, không từ request. Dồn email: giới hạn theo địa chỉ và IP. Sau khi đổi: hủy mọi phiên, gửi thông báo.
</details>

### E7
<details><summary>Xem đáp án</summary>

Sai chữ ký → 401 và đơn không đổi. Gửi lại đúng request sau 10 phút (đổi `Clock`) → 401. Trong 5 phút: cùng `eventId` → 200 nhưng chỉ ghi một lần. Sai số tiền → không đánh dấu đã trả, có cảnh báo.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Mọi request đều hợp lệ; hệ làm đúng yêu cầu. Sai ở *luật chơi*.
2. Gốc: rút tiền. Nhánh: tạo nhiều tài khoản (SIM ảo, email dùng một lần, giả lập) → tự giới thiệu; mua tài khoản thật; nhân viên cấp mã. Điểm chung: đổi ví thành thứ *bán lại được*.
3. Thưởng chỉ mở sau đơn hàng thật đầu tiên đã giao (nghiệp vụ, mạnh nhất: chi phí tấn công vượt phần thưởng); ví thưởng không mua được thẻ cào; giới hạn theo thiết bị + số điện thoại xác minh; trần 10 lượt/tháng và cảnh báo khi một thiết bị > 3 tài khoản. Ảnh hưởng: người thật nhận chậm vài ngày; gia đình chung thiết bị có thể bị chặn nhầm → có đường khiếu nại.
4. "Nếu tôi muốn kiếm tiền từ tính năng này thì làm sao?", thường do người vận hành/chống gian lận hoặc nghiệp vụ hỏi.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Đang xây gì, gì có thể sai, làm gì, đủ tốt chưa.
2. Nơi mức tin tưởng đổi.
3. Bảng §3.3.
4. Giảm, loại bỏ, chuyển, chấp nhận.
5. Khi ranh giới, dữ liệu nhạy cảm, quyền, tiền, hoặc agent thay đổi.
</details>
