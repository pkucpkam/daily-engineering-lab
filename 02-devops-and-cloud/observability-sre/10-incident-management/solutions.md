# OBS-10 · Đáp án — Incident & post-mortem

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

SEV1; SEV3; SEV1 (lộ dữ liệu, có thể kèm nghĩa vụ pháp lý); SEV3; tạm SEV1, hạ sau.
</details>

### E2
<details><summary>Xem đáp án</summary>

IC; Ops; Comms; Scribe; nói với IC, IC quyết định có làm và khi nào.
</details>

### E3
<details><summary>Xem đáp án</summary>

"Pipeline cho phép deploy khi migration chưa chạy." "Ca kiểm thử không có tình huống X; không có cách nào biết nó thiếu." "Cảnh báo nằm giữa 60 cái khác trong cùng giờ."
</details>

### E4
<details><summary>Xem đáp án</summary>

Bỏ quyền > CI chặn > cảnh báo nhanh hơn > checklist > email.
</details>

### E5
<details><summary>Xem đáp án</summary>

So mốc ghi lúc đó với trí nhớ hôm sau: thường lệch 5–15 phút và sai thứ tự.
</details>

### E6
<details><summary>Xem đáp án</summary>

Khách: "Một số giao dịch thanh toán đang không thành công. Tiền chưa bị trừ cho giao dịch lỗi [chỉ viết nếu đã xác nhận]. Cập nhật lúc 10:45." Sếp: thêm % và số giao dịch.
</details>

### E7
<details><summary>Xem đáp án</summary>

Hay bị bỏ sót nhất: vì sao phát hiện chậm, và áp lực thời gian/quy trình khiến thay đổi rủi ro được cho qua.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Bắt đầu 09:58; phát hiện 10:13 (**15 phút**, khách biết trước ở 10:03); giảm thiểu lần đầu 10:22; ổn định 10:34. Phát hiện là khoảng dài nhất, tiếp theo là 12 phút do phối hợp.
2. Timeout 50 giây lọt vào nhánh chính; review không thấy thay đổi cấu hình tạm; không có bulkhead nên đối tác chậm kéo cả service; cảnh báo `for: 15m`; không có IC; bản "tăng pool" build từ main vẫn chứa lỗi (rollback mà không revert); không có canary.
3. Ví dụ: (a) bulkhead + timeout trần 5 giây ép trong thư viện client [loại bỏ]; (b) burn-rate 1h/5m thay `for: 15m`, thử bằng diễn tập [phát hiện]; (c) rollback tự khóa deploy của service tới khi bản lỗi được revert [tự động chặn]; (d) quy ước IC, thử trong một game day [giảm thiểu]. Mỗi cái một chủ, hạn, cách kiểm.
4. Ba thay đổi song song và deploy đè: 10:22 → 10:34 = 12 phút.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Giữ toàn cảnh và quyết định; gõ lệnh thì mất tầm nhìn.
2. Khách đang đau; bằng chứng đã lưu thì tìm sau được.
3. Giấu, không báo chuyện suýt hỏng, dừng điều tra quá sớm.
4. Loại bỏ > chặn tự động > phát hiện > giảm thiểu > tài liệu > nhắc.
5. Lộ ra lưới an toàn không chủ đích, để biến nó thành có thật.
</details>
