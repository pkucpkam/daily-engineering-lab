# SEC-03 · Đáp án — JWT pitfalls

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

`alg=HS256`: algorithm confusion. `kid`: path traversal tới file rỗng → khóa HMAC rỗng, kẻ tấn công biết trước. `jku`: bắt server tải khóa của kẻ tấn công (và SSRF).
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Không gì. (b) Mọi claim. (c) Mọi claim. (d) Dò ra bí mật offline trong thời gian ngắn, rồi mọi claim. (e) Không sửa được, nhưng dùng được token của app khác.
</details>

### E3
<details><summary>Xem đáp án</summary>

24 giờ: 23 giờ 55 phút. 10 phút: 5 phút. Cộng refresh không xoay vòng: tới khi refresh hết hạn (nhiều ngày). Có xoay vòng: tới lần refresh kế tiếp của người còn lại; lúc đó cả họ bị thu hồi, chủ phải đăng nhập lại.
</details>

### E4
<details><summary>Xem đáp án</summary>

BFF (token không vào trình duyệt) > cookie HttpOnly (script không đọc) > biến JS (XSS vẫn đọc được khi trang mở, mất khi tải lại) > sessionStorage (đọc được, mất khi đóng tab) > localStorage (đọc được, tồn tại mãi).
</details>

### E5
<details><summary>Xem đáp án</summary>

Giả mạo: `none`; HS256 với khóa công khai; giữ nguyên chữ ký nhưng verifier chỉ `decode`. Bản sửa ấn định RS256 chặn cả ba. Nếu confusion không chạy: phải dùng *đúng chuỗi byte* mà verifier dùng làm khóa (`getEncoded()`, hoặc PEM kể cả ký tự xuống dòng).
</details>

### E6
<details><summary>Xem đáp án</summary>

`UPDATE refresh_token SET used_at = now() WHERE hash = ? AND used_at IS NULL`: 0 dòng = bị dùng lại → thu hồi `family_id`. Hai tab của người thật refresh cùng lúc sẽ bị báo oan: cho cửa sổ ân hạn vài giây trả về *cùng* token con, hoặc để client khóa một lần refresh. Lưu hash, không lưu token.
</details>

### E7
<details><summary>Xem đáp án</summary>

Sai: thay khóa và ký ngay → tới 5 phút 401 ở các API có cache cũ. Giảm nhẹ: API gặp `kid` lạ thì tải lại JWKS ngay, *có giới hạn tần suất* (để không bị dùng làm đòn DoS). Đúng: công bố trước, đợi > 5 phút, ký mới.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Tự ký token cho bất kỳ `sub`, `role=ADMIN`, ở mọi service, đối tác, cả staging.
2. **Đổi ngay** cho production: khóa đã lộ 5 tháng; mỗi phút thêm là quyền admin mở cho cả internet. Giá: 200.000 người đăng nhập lại lúc 2 giờ sáng, rẻ hơn nhiều so với 9 giờ. Đổi có chuyển tiếp nghĩa là *vẫn chấp nhận khóa đã lộ*. Chuẩn bị IdP chịu đợt đăng nhập lại; ba đối tác gọi điện trước, chấp nhận họ gián đoạn.
3. Chữ ký giả và thật giống hệt nhau. Dấu vết: token có `iat` không khớp bất kỳ lần đăng nhập nào trong log IdP; `sub` hoạt động từ IP/thiết bị lạ; hành động admin của người không phải admin trong DB; gọi admin ngoài giờ.
4. Danh sách service; sinh khóa mới vào secret manager; triển khai đồng loạt bằng cấu hình (không build lại); staging khóa riêng; kiểm tra khóa cũ bị từ chối ở *từng* service; thu hồi repo, nhưng coi như đã bị sao chép.
5. RS256/ES256: service và đối tác chỉ giữ khóa công khai. Khóa riêng trong KMS. Mỗi môi trường, mỗi đối tác một issuer/aud. Hạn 10 phút, có `jti`. Quét secret ([SEC-05](../05-secret-handling/README.md)). Tra vai trò admin từ DB ở endpoint nhạy cảm.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Server dùng RS256; kẻ tấn công ký HS256 bằng khóa công khai; verifier theo `alg` trong token dùng khóa công khai làm bí mật HMAC; khớp.
2. Base64 ai cũng giải được.
3. Xem bảng §3.5.
4. localStorage: mang token đi dùng nơi khác. HttpOnly: chỉ lợi dụng được khi tab đang mở.
5. Công bố trước, chờ cache, ký mới, chờ hết hạn, gỡ cũ.
</details>
