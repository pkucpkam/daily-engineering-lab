# SEC-03 · Bài tập — JWT pitfalls

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đọc header
Token có header `{"alg":"HS256","kid":"../../dev/null","jku":"https://evil.example/keys"}` gửi tới API dùng RS256. Mỗi trường đang thử tấn công gì?

### E2. Sửa được không?
Kẻ tấn công có một token hợp lệ của chính mình. Họ đổi được gì nếu: (a) verifier đúng; (b) chấp nhận `none`; (c) nhầm HS/RS; (d) HS256 bí mật là `company2020`; (e) không kiểm tra `aud`?

### E3. Tính thiệt hại
Token bị trộm lúc 10:05. Hạn cấp 10:00. So thời gian kẻ trộm dùng được với hạn 24 giờ, 10 phút, và 10 phút + trộm cả refresh token (có và không xoay vòng).

### E4. Nơi lưu
Xếp hạng cho SPA ngân hàng: localStorage, sessionStorage, biến JS, cookie HttpOnly chứa token, BFF. Lý do một dòng mỗi cái.

## 🟡 L2 — Apply
### E5. Tấn công verifier
Làm [lab/](./lab/README.md).
- [ ] Ba cách giả mạo thành công trên bản lỗi, thất bại trên bản sửa.

### E6. Refresh rotation
Cài bảng `refresh_token(hash, family_id, used_at, expires_at)`; dùng lại token cũ thì thu hồi cả họ.
- [ ] Test: kẻ trộm và chủ cùng dùng; xử lý hai request refresh gần như đồng thời của *cùng* người dùng thật.

### E7. Xoay khóa không gián đoạn
Mô phỏng IdP + API với JWKS có cache 5 phút; viết kịch bản xoay đúng và sai.
- [ ] Đếm 401 của mỗi kịch bản.

## 🔴 L3 — Deep
### E8. Đêm lộ khóa
```text
HS256, một bí mật dùng chung cho 14 service + 3 đối tác + môi trường staging
02:00 bí mật nằm trong một repo GitHub công khai của nhà thầu cũ (đã 5 tháng)
Access token hạn 12 giờ, chứa role. Không có jti, không có danh sách chặn
Log API không ghi iss/aud/kid. 200.000 người dùng đang đăng nhập, 09:00 là giờ cao điểm
```
1. Kẻ có khóa làm được gì? 2. Quyết định trong 30 phút đầu; so "đổi khóa ngay" và "đổi có chuyển tiếp". 3. Vì sao không thể biết token nào là giả? Còn tìm dấu vết bằng gì? 4. Kế hoạch đổi khóa cho 14 service + 3 đối tác. 5. Thiết kế lại để lần sau phạm vi nhỏ hơn.
- [ ] Bảo vệ quyết định ở câu 2 bằng cái giá của mỗi phía.

## 🏆 Challenge
Thay access token JWT bằng PASETO v4.public trong lab; viết nửa trang: nó loại bỏ những lỗi nào *bằng thiết kế*.

---
➡️ Đáp án: [solutions.md](./solutions.md)
