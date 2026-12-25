# SEC-02 · Đáp án — OAuth2 & OIDC

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Code + PKCE, public client, mở bằng trình duyệt hệ thống. (b) Client credentials. (c) Device code hoặc code + PKCE với cổng localhost. (d) Code + PKCE với màn hình đồng ý, scope hẹp. (e) Session cookie là đủ.
</details>

### E2
<details><summary>Xem đáp án</summary>

`state`: kẻ xấu cho nạn nhân mở link callback mang *code của kẻ xấu* → nạn nhân đăng nhập vào tài khoản của kẻ xấu và nhập dữ liệu vào đó. `code_verifier`: chặn được code là đổi được token. `redirect_uri`: code gửi tới trang kẻ xấu kiểm soát. `nonce`: dùng lại id_token cũ đã đánh cắp để đăng nhập.
</details>

### E3
<details><summary>Xem đáp án</summary>

`aud` = client → là id_token (hoặc access token cấu hình sai). Order API **không** nhận. Chú ý: aud là app khác; scope không có quyền đơn hàng; hạn 24 giờ (86.400 s) quá dài; có email là dữ liệu cá nhân.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) RBAC. (b) ABAC/quan hệ. (c) RBAC + thuộc tính số tiền. (d) Quan hệ (ReBAC) hoặc bảng chia sẻ.
</details>

### E5
<details><summary>Xem đáp án</summary>

Không token 401; hết hạn 401; sửa một ký tự chữ ký 401; sai aud 401; thiếu scope 403; đủ 200. Nếu "sai aud" ra 200: quên `audiences`. Hết hạn mà vẫn 200 trong 60 giây đầu: Spring cho lệch đồng hồ 60 giây mặc định.
</details>

### E6
<details><summary>Xem đáp án</summary>

`verifier` = Base64URL (không `=`) của 32 byte `SecureRandom`; `challenge` = Base64URL(SHA-256(verifier ASCII)). Đổi lần hai: `invalid_grant`, và server tốt còn thu hồi token đã cấp từ code đó. Verifier sai: `invalid_grant`.
</details>

### E7
<details><summary>Xem đáp án</summary>

Luật phụ thuộc *đơn hàng* (chi nhánh, số tiền), không biết lúc cấp token; và hạn mức đổi phải có hiệu lực ngay.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. (i) Không kiểm tra aud với realm có bên thứ ba: nghiêm trọng nhất. (ii) localStorage + 24h: một XSS là mất cả ngày truy cập. (iii) Không thu hồi được. (iv) Implicit. (v) Tải khóa mỗi request: chậm, và Keycloak chết là API chết.
2. Nhân viên đăng nhập app khảo sát. App (hoặc kẻ chiếm được nó) giữ token đó, chữ ký hợp lệ của realm. Gọi Order API với nó → qua, kèm 180 vai trò của nhân viên.
3. Header 14 KB vượt giới hạn mặc định 8 KB của nhiều server/proxy; chỉ người có nhiều vai trò gặp.
4. BFF với code + PKCE, cookie `HttpOnly; Secure; SameSite=Lax`; access token 10 phút, `aud=order-api`; refresh xoay vòng phía server; JWKS cache; vai trò thô trong token, quyền chi tiết ở service; app bên ngoài sang realm riêng.
5. (1) API ghi log `aud` thực tế, chưa chặn. (2) Cấu hình audience cho client đúng, chờ 24 giờ. (3) Bật kiểm tra aud. (4) Cache JWKS. (5) Rút hạn token dần 24h → 8h → 1h. (6) BFF theo từng màn hình. (7) Tắt implicit khi log không còn ai dùng. (8) Tách realm.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Ủy quyền không đưa mật khẩu; OIDC thêm danh tính chuẩn hóa.
2. Đánh cắp authorization code.
3. Token trong URL, không gắn với client, lý do kỹ thuật cũ đã hết.
4. Sai đối tượng; API chấp nhận nghĩa là không kiểm tra aud.
5. Khi quyền phụ thuộc vào chính bản ghi hoặc ngữ cảnh.
</details>
