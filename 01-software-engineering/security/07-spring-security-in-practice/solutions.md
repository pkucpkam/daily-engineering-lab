# SEC-07 · Đáp án — Spring Security thực hành

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) 401. (b) 403. (c) 404 (giấu sự tồn tại). (d) **200**: chain công khai không có `BearerTokenAuthenticationFilter` nên không ai đọc token. (e) 403: `denyAll` chặn mọi người. (f) **200**: biên lệch đồng hồ 60 giây.
</details>

### E2
<details><summary>Xem đáp án</summary>

`/orders/admin/**` khớp `/orders/**` trước nên mọi người đã đăng nhập đều vào được. Đảo hai dòng. `anyRequest().permitAll()` làm endpoint mới tự động công khai: đổi thành `denyAll()`.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Tùy thứ tự proxy. Nếu kiểm tra quyền chạy *bên trong* thread mới thì không thấy `Authentication` và ném `AuthenticationCredentialsNotFoundException`: chặn nhầm, không phải lọt. Hãy đặt annotation trên method đồng bộ gọi trước đó. (b) Không. (c) Không. (d) Không, và không cảnh báo. (e) Không: không có proxy.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) Không: trình duyệt không tự gắn header. (b) **Có**: cookie tự gửi, `HttpOnly` chỉ chống đọc bằng script. (c) Có. (d) Không: chữ ký xác thực nguồn, không có cookie; nhưng cần chống phát lại.
</details>

### E5
<details><summary>Xem đáp án</summary>

- Bỏ validator `aud` → `tokenForAnotherAudienceOrIssuerIsRejected` đỏ.
- Bỏ `@EnableMethodSecurity` → `selfInvocationSkipsPreAuthorize` đỏ (ở lời gọi `purge()` trực tiếp). Riêng `approve` với người thường **vẫn 403**, vì `OrderPolicy` cũng kiểm tra vai trò: phòng thủ nhiều lớp che mất việc một lớp đã hỏng.
- Bỏ `denyAll` (đổi thành `authenticated()`) → `publicChainNeedsNoTokenAndForgottenEndpointIsClosed` và `CatchAllAdviceTest` đỏ.

Lớp chưa có test: scope `orders:write` cho POST. Viết: quản lý chỉ có scope `orders:read` gọi `approve` phải nhận 403. Hãy tìm thêm.
</details>

### E6
<details><summary>Xem đáp án</summary>

```java
Page<Order> list(Authentication user, Pageable page) {
    return isManager(user) ? repo.findByBranch(branchOf(user), page) : repo.findByOwnerId(user.getName(), page);
}
```
`@PostFilter`: lấy 20 dòng rồi bỏ 17 dòng của người khác, trang chỉ còn 3 dòng; tổng số trang tính trên dữ liệu người khác (rò thông tin); nhiều trang rỗng. Nó cũng nạp dữ liệu không được phép vào bộ nhớ.
</details>

### E7
<details><summary>Xem đáp án</summary>

Bọc executor: `ContextPropagationSolutionTest`. Truyền tham số: `audit.record(user.getName(), orderId, "APPROVED")`.

Chọn **truyền tham số**. Chữ ký method nói rõ nó cần gì, test không cần dựng ThreadLocal, và chạy được khi nguồn là Kafka hay job. Bọc executor hợp khi code phía sau (thư viện, `@PreAuthorize` ở tầng dưới) buộc phải đọc `SecurityContextHolder`.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1. Vấn đề, nặng trước:**
1. `PUT /users/{id}`: ai đăng nhập cũng sửa được người khác (BOLA).
2. `@RequestBody User` là entity: gửi thêm `"role":"ADMIN"` để tự nâng quyền (mass assignment), và field không gửi bị ghi `null` ([ARCH-12 §3.7](../../backend-architecture/12-jpa-hibernate-internals/README.md)).
3. `GET /invoices/{id}`: BOLA.
4. Tắt CSRF trong khi token nằm trong cookie.
5. `setJwtValidator(new JwtIssuerValidator)` thay bộ mặc định → **token hết hạn vẫn dùng được mãi**.
6. Không kiểm tra `aud`.
7. Chain `actuator` không có `@Order`, và chain `api` khớp mọi URL. Nếu chain `api` đứng trước, bản Spring Security trong lab từ chối khởi động (`UnreachableFilterChainException`, đã thử); bản cũ không có kiểm tra này thì chain sau âm thầm vô dụng. Khi đó `/actuator` rơi vào `permitAll`.
8. Chain `actuator` không khai báo cách xác thực nào, nên dù đúng thứ tự cũng không ai có `ROLE_OPS`.
9. `anyRequest().permitAll()`.
10. Handler chung: biến 403 thành 500 và trả `e.getMessage()` ra ngoài (lộ SQL, tên bảng).

**2. Ba kịch bản.** (1+2) Đăng ký tài khoản thường, `PUT /users/<id của mình>` kèm `role=ADMIN`. (4) Trang lạ tự gửi form tới `/api/...`, trình duyệt kèm cookie, filter tự viết biến nó thành Bearer hợp lệ. (5) Token lộ trong log từ năm ngoái vẫn vào được.

**3. Viết lại:** `@Order(1)` cho actuator kèm `oauth2ResourceServer`; `@Order(2)` cho api với `denyAll` cuối; dùng `issuer-uri` + `audiences`, bỏ decoder tự viết; giữ cookie thì bật CSRF và `SameSite`; DTO chỉ có field được sửa; policy theo bản ghi; handler riêng cho lỗi bảo mật, thông báo chung chung cho 500.

**4. Test từ chối:** không token; hết hạn; sai `aud`; sai `iss`; sai scope; người A đọc hóa đơn B; người A sửa người B; body có `role` không đổi vai trò; người thường vào `/actuator/env`; POST từ origin lạ không có token CSRF; endpoint chưa khai báo trả 403.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Container → `FilterChainProxy` → một chain → filter Bearer (token sai: 401) → `AuthorizationFilter` (ẩn danh: 401; thiếu quyền: 403) → DispatcherServlet → controller.
2. Cái đầu chọn chain, cái sau chọn luật trong chain. Hai chain cùng khớp: chỉ chain đứng trước chạy.
3. Chữ ký, `exp`/`nbf`, `iss`, `aud`. `aud` phải tự cấu hình; `iss` chỉ có khi đặt `issuer-uri`.
4. URL, method, bản ghi. Thiếu tầng cuối: BOLA.
5. Quên `@EnableMethodSecurity`, tự gọi qua `this`, method private/object không do Spring quản lý.
</details>
