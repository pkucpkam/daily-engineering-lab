# SEC-07 · Bài tập — Spring Security thực hành

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. 401, 403, 404 hay 200?
Với cấu hình của lab: (a) không token, `GET /orders/1`. (b) An, scope `profile`, `GET /orders/1`. (c) An đọc đơn của Bình. (d) token rác, `GET /public/health`. (e) quản lý, `GET /reports/revenue`. (f) token hết hạn 30 giây trước.

### E2. Tìm lỗi thứ tự
```java
http.authorizeHttpRequests(a -> a
    .requestMatchers("/orders/**").authenticated()
    .requestMatchers("/orders/admin/**").hasRole("ADMIN")
    .anyRequest().permitAll());
```

### E3. Có tác dụng không?
`@PreAuthorize("hasRole('ADMIN')")` trong từng trường hợp: (a) `@Async` method public, gọi từ controller. (b) method `private`. (c) gọi từ method khác trong cùng bean. (d) quên `@EnableMethodSecurity`. (e) method trong class tự `new`.

### E4. CSRF
Có cần bật không: (a) SPA gửi Bearer từ bộ nhớ. (b) JWT lưu trong cookie `HttpOnly`. (c) trang render phía server dùng session. (d) webhook từ đối tác có chữ ký.

## 🟡 L2 — Apply

### E5. Chạy lab và phá từng lớp
Làm [lab/](./lab/README.md).
- [ ] Bỏ lần lượt: validator `aud`, `@EnableMethodSecurity`, `denyAll`. Ghi test nào đỏ. Có lớp nào bỏ đi mà *không* test nào đỏ không? Nếu có, viết test đó.

### E6. Danh sách theo quyền
Thêm `GET /orders`: khách thấy đơn của mình, quản lý thấy cả chi nhánh. Có phân trang.
- [ ] Điều kiện nằm trong lớp truy vấn, không dùng `@PostFilter`. Giải thích bằng ví dụ vì sao `@PostFilter` làm sai phân trang.

### E7. Việc chạy nền
Duyệt đơn xong thì ghi audit trên thread khác, có tên người duyệt.
- [ ] Làm hai cách: bọc executor, và truyền tham số. Chọn một, nêu lý do.

## 🔴 L3 — Deep

### E8. Review pull request
```java
@Bean SecurityFilterChain api(HttpSecurity http) throws Exception {
  return http.csrf(c -> c.disable())
    .authorizeHttpRequests(a -> a.requestMatchers("/api/**").authenticated().anyRequest().permitAll())
    .oauth2ResourceServer(o -> o.jwt(withDefaults())).build(); }
@Bean SecurityFilterChain actuator(HttpSecurity http) throws Exception {
  return http.securityMatcher("/actuator/**")
    .authorizeHttpRequests(a -> a.anyRequest().hasRole("OPS")).build(); }
@Bean JwtDecoder decoder() {
  var d = NimbusJwtDecoder.withJwkSetUri(url).build();
  d.setJwtValidator(new JwtIssuerValidator(issuer)); return d; }

@GetMapping("/api/invoices/{id}") Invoice get(@PathVariable Long id) { return repo.findById(id).orElseThrow(); }
@PutMapping("/api/users/{id}") User update(@PathVariable Long id, @RequestBody User body) { body.setId(id); return repo.save(body); }
@ExceptionHandler(Exception.class) ResponseEntity<String> any(Exception e) { return status(500).body(e.getMessage()); }
```
Token lưu trong cookie để "chống XSS"; một filter tự viết chuyển cookie thành header.
1. Liệt kê ít nhất 8 vấn đề, xếp theo mức nghiêm trọng. 2. Với 3 vấn đề nặng nhất, mô tả kẻ tấn công làm gì. 3. Viết lại. 4. Viết danh sách test từ chối cần có.

## 🏆 Challenge
**Gắn với:** Project 1. Thêm Keycloak vào Compose, bảo vệ API đặt hàng, có policy theo bản ghi và nhóm test dùng token ký thật.

---
➡️ Đáp án: [solutions.md](./solutions.md)
