# SEC-02 · Bài tập — OAuth2 & OIDC

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Chọn luồng
(a) App mobile bán hàng. (b) Job đêm gọi API kho. (c) CLI nội bộ. (d) Đối tác đọc đơn của khách khi khách đồng ý. (e) Trang quản trị render phía server, một ứng dụng.

### E2. Bỏ đi thì sao?
Mô tả tấn công khi thiếu từng thứ: `state`; `code_verifier`; khớp chính xác `redirect_uri`; `nonce`.

### E3. Đọc token
```json
{"iss":"https://auth.example.com/realms/shop","aud":"marketing-app","sub":"u-77","azp":"marketing-app",
 "scope":"openid email","email":"an@example.com","iat":1766620800,"exp":1766707200}
```
Đây có thể là loại token nào? Order API có nên nhận không? Nêu ba điểm cần chú ý.

### E4. RBAC hay ABAC?
(a) Chỉ admin tạo người dùng. (b) Bác sĩ xem bệnh án của bệnh nhân mình phụ trách. (c) Duyệt chi dưới hạn mức theo cấp bậc. (d) Người được chia sẻ tài liệu.

## 🟡 L2 — Apply
### E5. Keycloak + API
Làm [lab/](./lab/README.md).
- [ ] Sáu tình huống token trả đúng 200/401/403.

### E6. PKCE bằng tay
Tính `code_verifier`, `code_challenge` bằng Java; chạy luồng code trong trình duyệt và đổi code bằng `curl`.
- [ ] Đổi code hai lần, và đổi với verifier sai: ghi lại lỗi.

### E7. Quyền chi tiết
Thêm `OrderPolicy.canApprove(user, order)` theo chi nhánh và hạn mức; dùng qua `@PreAuthorize("@orderPolicy.canApprove(...)")`.
- [ ] Test cả nhánh từ chối; giải thích vì sao luật này không nằm trong token.

## 🔴 L3 — Deep
### E8. Review thiết kế
```text
SPA nhận token bằng implicit, lưu localStorage, hạn 24h, không refresh
API kiểm tra chữ ký bằng khóa công khai tải mỗi request; không kiểm tra aud ("mọi token do Keycloak nhà mình ký")
Realm dùng chung cho 9 app, có app khảo sát do bên ngoài làm
Vai trò của người dùng (tới 180 vai) nằm trong token; header Authorization ~14 KB
Đăng xuất = xóa localStorage
```
1. Liệt kê rủi ro, xếp theo mức nghiêm trọng. 2. Dựng một tấn công cụ thể từ app khảo sát sang Order API. 3. Vì sao thỉnh thoảng có lỗi 431/400 với một số nhân viên? 4. Thiết kế lại. 5. Lộ trình chuyển đổi không làm mọi người đăng xuất cùng lúc.
- [ ] Mỗi bước chuyển đổi chạy được độc lập.

## 🏆 Challenge
Viết resource server tối thiểu bằng JDK thuần: tải JWKS, cache, kiểm tra RS256, `iss`, `aud`, `exp` có biên lệch 60 giây, và xử lý xoay khóa.

---
➡️ Đáp án: [solutions.md](./solutions.md)
