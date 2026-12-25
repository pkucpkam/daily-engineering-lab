# SEC-04 · Bài tập — Injection, XSS, CSRF

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).
> Chỉ thử trên lab của mình.

## 🟢 L1 — Recall
### E1. An toàn không?
(a) `prepareStatement("… WHERE name = '" + n + "'")`; (b) `"… ORDER BY " + OrderSort.valueOf(s).clause`; (c) MyBatis `WHERE id = ${id}`; (d) `"… LIMIT " + Integer.parseInt(x)`; (e) JPQL `"FROM User u WHERE u.email = '" + e + "'"`; (f) `WHERE id = ANY(?)` với mảng.

### E2. Ngữ cảnh XSS
Dữ liệu `name` xuất ở bốn nơi: `<b>…</b>`, `<a href="…">`, `<script>var n = "…"</script>`, response JSON. Cách phòng từng nơi?

### E3. CSRF được không?
(a) API, token trong header. (b) API, cookie `SameSite=Strict`. (c) Cookie Lax, `GET /logout`. (d) Cookie `None`, có token CSRF. (e) Cookie Lax, trang có XSS.

### E4. Đọc log
```text
ERROR: syntax error at or near "union" … GET /search?q=x'%20union%20select…
200 GET /products?sort=(case%20when%20(select…)…)   ×4.200 lần trong 10 phút, cùng IP
```
Dòng nào đáng sợ hơn? Vì sao?

## 🟡 L2 — Apply
### E5. Khai thác và vá
Làm [lab/](./lab/README.md).
- [ ] Bốn cách khai thác trên bản lỗi, không cách nào trên bản vá.

### E6. Rà mã nguồn
Viết 3 luật Semgrep (hoặc regex có kiểm tra bằng tay) cho JDBC ghép chuỗi, `th:utext`, `exec`. Chạy trên một codebase.
- [ ] Bảng: phát hiện, thật/giả, cách sửa.

### E7. CSRF thấy tận mắt
App nhỏ dùng cookie + trang tấn công ở cổng khác. Thử SameSite None/Lax/Strict với GET và POST.
- [ ] Bảng 6 ô, giải thích vì sao `localhost:8080` và `localhost:9090` là *cùng site*, và cách thử đúng.

## 🔴 L3 — Deep
### E8. Second-order
```text
Đăng ký: username lưu bằng PreparedStatement (đúng).
Báo cáo đêm (viết 2019): "SELECT … FROM audit WHERE actor = '" + user.getUsername() + "'"
Chạy bằng tài khoản DB sở hữu schema. Kết quả gửi email cho quản trị viên, dạng HTML, không escape.
03:00 bảng audit rỗng. Email có một dòng username rất dài.
WAF không ghi nhận gì.
```
1. Dựng chuỗi tấn công. 2. Vì sao WAF, kiểm tra đầu vào lúc đăng ký, và pentest endpoint đều bỏ sót? 3. Tìm *hai* lỗ hổng trong job. 4. Sửa ở mọi lớp. 5. Tìm các chỗ tương tự trong codebase 400.000 dòng thế nào?
- [ ] Có biện pháp giới hạn thiệt hại độc lập với việc vá code.

## 🏆 Challenge
Bật CSP nghiêm (nonce, không `unsafe-inline`) cho một app Thymeleaf thật; ghi lại những gì vỡ và cách sửa.

---
➡️ Đáp án: [solutions.md](./solutions.md)
