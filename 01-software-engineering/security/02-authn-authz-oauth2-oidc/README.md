---
id: SEC-02
title: "AuthN/AuthZ: OAuth2 & OIDC"
domain: 01-software-engineering/security
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [SEC-01]
related_lessons: []
related_existing: [01-software-engineering/concept-decisions/session-vs-cookie-vs-token.md]
last_updated: 2026-12-25
---

# SEC-02 · AuthN/AuthZ: OAuth2 & OIDC

> **TL;DR** — **Authentication** trả lời "bạn là ai", **authorization** trả lời "bạn được làm gì".
> - **OAuth2** là giao thức *ủy quyền*: cho app A quyền gọi API B thay bạn mà không đưa mật khẩu. **OIDC** thêm một lớp mỏng để *đăng nhập*, bằng `id_token`.
> - Có người dùng → **authorization code + PKCE**. Máy gọi máy → **client credentials**. Implicit và password grant: đã bị loại.
> - `access_token` cho API. `id_token` cho ứng dụng đăng nhập. `refresh_token` để xin token mới. Đừng gửi nhầm chỗ.
> - Token nói *bạn là ai và có scope gì*; quyền trên **từng bản ghi** vẫn là việc của bạn.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Application Security |
| **Tiên quyết** | [SEC-01](../01-owasp-top10-backend/README.md) |
| **Đã có trong repo** | [session-vs-cookie-vs-token.md](../../concept-decisions/session-vs-cookie-vs-token.md) — link tới, không viết lại |

**Phạm vi bắt buộc**
- authentication vs authorization
- OAuth2 flows (authorization code + PKCE, client credentials)
- OIDC id_token
- RBAC vs ABAC
- Spring Security resource server

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao implicit flow bị loại bỏ? → §3.3
- Access token vs refresh token vs id token? → §3.4

**Ý tưởng lab / demo**
- Keycloak bằng Docker + Spring resource server bảo vệ API

**Tài liệu gốc gợi ý**
- OWASP Top 10
- OWASP Cheat Sheet Series
- RFC 6749, OIDC Core
- Threat Modeling (Shostack)

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (75') | §1–§3.3 | E1, E2 | vẽ lại được luồng code + PKCE mà không nhìn |
| 2 (75') | §3.4–§4 | E3, E4 | cấu hình được resource server kiểm tra đúng `iss`, `aud`, scope |
| 3 (cuối tuần) | §5–§8 | [lab/](./lab/README.md) Keycloak, E5–E8 | gọi được API bằng token thật, giải thích từng claim |

**Hướng tiếp cận:** với mỗi bước của luồng, hỏi: "nếu bỏ bước này, kẻ tấn công làm được gì?". `state`, `code_verifier`, `nonce`, `redirect_uri` mỗi cái chặn một kiểu tấn công cụ thể.

## 1. Vấn đề: tại sao phải biết cái này?

Một app quản lý chi tiêu muốn đọc email ngân hàng của bạn. Cách cũ: xin *mật khẩu Gmail*. App đó giờ đọc được mọi thứ, mãi mãi, và bạn chỉ thu hồi được bằng cách đổi mật khẩu.

OAuth2: bạn đăng nhập *ở Google*, đồng ý "chỉ đọc email", Google đưa app một token có phạm vi, có hạn, thu hồi được. Cùng cơ chế đó, công ty có 15 ứng dụng dùng chung một nơi đăng nhập (SSO).

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** thẻ phòng khách sạn. Lễ tân (authorization server) kiểm tra giấy tờ rồi phát thẻ. Ổ khóa (resource server) chỉ xem thẻ, không cần biết bạn là ai. **id_token** thì như phiếu đăng ký ghi tên bạn: đưa cho người cần biết bạn là ai, *không dùng để mở cửa*.

```mermaid
sequenceDiagram
    participant U as Trình duyệt
    participant C as Ứng dụng (client)
    participant A as Authorization server
    participant R as API (resource server)
    C->>U: chuyển hướng tới A (client_id, redirect_uri, scope, state, code_challenge)
    U->>A: đăng nhập, đồng ý
    A-->>U: chuyển về redirect_uri?code=…&state=…
    U->>C: code
    C->>A: code + code_verifier (kênh sau)
    A-->>C: access_token, id_token, refresh_token
    C->>R: Authorization: Bearer access_token
    R->>R: kiểm tra chữ ký, iss, aud, exp, scope
```
**Chỗ ẩn dụ không còn đúng:** thẻ phòng mất thì lễ tân hủy ngay. Token JWT tự chứa vẫn dùng được tới khi hết hạn ([SEC-03](../03-jwt-pitfalls/README.md)).

## 3. Cơ chế bên trong

### 3.1 Bốn vai
Resource owner (người dùng), client (ứng dụng), authorization server (Keycloak, Entra ID, Google), resource server (API của bạn). **Client confidential** giữ được bí mật (backend); **public** thì không (SPA, mobile): mọi thứ trong đó đều đọc được.

### 3.2 Chọn luồng
| Tình huống | Luồng |
| :--- | :--- |
| Web, SPA, mobile có người dùng | Authorization code + PKCE |
| Service gọi service, job | Client credentials |
| TV, CLI không có trình duyệt | Device code |
| ~~SPA nhận token qua URL~~ | ~~Implicit~~ |
| ~~App hỏi thẳng mật khẩu~~ | ~~Password grant~~ |

**PKCE:** client sinh `code_verifier` ngẫu nhiên, gửi trước `code_challenge = SHA256(verifier)`. Lúc đổi code phải trình verifier. Kẻ chặn được `code` (app độc trên điện thoại đăng ký cùng URL scheme) không có verifier nên vô dụng. Dùng cho *mọi* client, kể cả confidential.

- `state`: chống CSRF, ghép response với đúng phiên đã bắt đầu.
- `nonce`: chống dùng lại `id_token`.
- `redirect_uri`: so khớp **chính xác**, không ký tự đại diện.

### 3.3 Vì sao implicit flow bị loại bỏ?
Implicit trả token *thẳng trong URL* (`#access_token=…`):
1. Token nằm trong lịch sử trình duyệt, có thể rò qua script bên thứ ba, extension.
2. Không có bước đổi code nên không có gì gắn token với client đã xin: token bị chèn hoặc đánh cắp cũng dùng được.
3. Không có refresh token an toàn → phải xin lại qua iframe ẩn, nay bị chặn cookie bên thứ ba.
4. Lý do tồn tại đã mất: trước đây trình duyệt không gọi được token endpoint khác miền; nay có CORS và PKCE.

OAuth 2.1 (đang hoàn thiện) bỏ cả implicit lẫn password grant. RFC 9700 (Security BCP) cũng khuyến nghị như vậy.

### 3.4 Access token, refresh token, id token khác nhau ra sao?
| | access_token | id_token | refresh_token |
| :--- | :--- | :--- | :--- |
| Dành cho | **API** | **ứng dụng đăng nhập** | authorization server |
| Nói gì | được phép làm gì | bạn là ai, đăng nhập lúc nào | xin token mới |
| `aud` | API | client_id | — |
| Hạn thường | 5–15 phút | vài phút | giờ tới tuần |
| Định dạng | JWT hoặc chuỗi mờ | luôn JWT | thường chuỗi mờ |
| Lộ thì | gọi API tới khi hết hạn | lộ thông tin cá nhân | **nặng nhất**: lấy token mãi |

Lỗi kinh điển: gửi `id_token` làm Bearer cho API. API nào nhận nó nghĩa là không kiểm tra `aud`: token cấp cho *ứng dụng bất kỳ* của cùng nhà cung cấp cũng vào được.

**Refresh token rotation:** mỗi lần dùng đổi token mới; token cũ bị dùng lại → coi là bị trộm → thu hồi cả họ.

### 3.5 RBAC và ABAC
| | RBAC | ABAC |
| :--- | :--- | :--- |
| Quyết theo | vai trò | thuộc tính của người, tài nguyên, ngữ cảnh |
| Ví dụ | `KE_TOAN` duyệt được hóa đơn | kế toán duyệt hóa đơn *của chi nhánh mình, dưới 50 triệu, giờ hành chính* |
| Hỏng khi | bùng nổ vai trò: `KE_TOAN_HN_DUOI_50TR` | khó trả lời "ai xem được tài liệu này?" |

Thực tế: RBAC cho chức năng (thô), luật thuộc tính trong code cho dữ liệu (mịn). Quan hệ phức tạp kiểu Google Drive: ReBAC (OpenFGA, SpiceDB).

**Đừng nhét mọi quyền vào token:** token phình, và đổi quyền phải chờ token hết hạn. Token chứa danh tính + scope thô; quyền chi tiết tra ở service.

## 4. Code minh họa

### 4.1 Resource server
```yaml
spring.security.oauth2.resourceserver.jwt:
  issuer-uri: https://auth.example.com/realms/shop     # tự tải JWKS, kiểm tra iss, exp
  audiences: shop-api                                  # ❗ không đặt thì KHÔNG kiểm tra aud
```
```java
@Bean
SecurityFilterChain api(HttpSecurity http) throws Exception {
    return http
            .authorizeHttpRequests(rules -> rules
                    .requestMatchers(HttpMethod.GET, "/api/orders/**").hasAuthority("SCOPE_orders.read")
                    .requestMatchers("/api/orders/**").hasAuthority("SCOPE_orders.write")
                    .anyRequest().denyAll())
            .oauth2ResourceServer(server -> server.jwt(withDefaults()))
            .sessionManagement(session -> session.sessionCreationPolicy(STATELESS))
            .csrf(csrf -> csrf.disable())            // chỉ vì token ở header, không ở cookie: xem SEC-04
            .build();
}
```
Scope nói *ứng dụng* được làm gì; vẫn phải kiểm tra đơn này của ai:
```java
orders.findByIdAndCustomerId(id, jwt.getSubject())
```

### 4.2 SPA: để token ở đâu?
**BFF (backend for frontend):** backend nhỏ giữ token trong session, trình duyệt chỉ có cookie `HttpOnly`. Token không bao giờ chạm JavaScript. Đây là khuyến nghị cho ứng dụng nhạy cảm.

### 4.3 Service gọi service
Client credentials, token cache tới gần hết hạn. Truyền tiếp token của người dùng qua 5 service làm token đó có quyền ở mọi nơi; dùng *token exchange* (RFC 8693) để thu hẹp `aud`.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Access token 10 phút | nhân viên nghỉ việc mất quyền trong 10 phút | JWT không thu hồi được |
| Kiểm tra `aud` | app khác trong công ty không đọc được đơn hàng | chữ ký đúng chưa đủ |
| IdP riêng | một nơi bật MFA, khóa tài khoản | không tự viết đăng nhập |

### 4.4 Legacy corner
SAML làm SSO cho hệ doanh nghiệp bằng XML; Keycloak nói được cả hai nên làm cầu nối. JBoss: `web.xml` + security domain JAAS/LDAP. Đường đi dần: đặt reverse proxy xác thực OIDC phía trước (oauth2-proxy, mod_auth_openidc) và truyền danh tính bằng header, *với điều kiện* app chỉ nhận kết nối từ proxy và proxy xóa header đó khỏi request của client.

## 5. Quan sát & đo đạc
- Tỉ lệ 401/403 theo client, theo lý do (hết hạn, sai aud, thiếu scope).
- Đăng nhập thất bại theo tài khoản và IP; refresh token bị dùng lại.
- Lỗi tải JWKS: xoay khóa sai là *mọi* request 401.

## 6. Trade-offs & khi nào KHÔNG dùng
Một ứng dụng web render phía server, một DB người dùng: **session cookie** đơn giản hơn, thu hồi được ngay. Đừng thêm OAuth2 vì nghe hiện đại. Cần nó khi: nhiều ứng dụng, SSO, bên thứ ba, mobile. Đừng tự viết authorization server.

## 7. Cạm bẫy production
1. **Không kiểm tra `aud`** — token của app khác dùng được.
2. **Client secret trong app mobile/SPA** — không còn là bí mật.
3. **`redirect_uri` có ký tự đại diện** — kết hợp open redirect là lộ code.
4. **Ghép tài khoản theo email** khi `email_verified=false` — chiếm tài khoản.
5. **Đăng xuất chỉ xóa cookie của app** — phiên ở IdP còn, bấm đăng nhập là vào lại ngay.

## 8. Liên hệ thực tế công việc
- Lấy một access token ở môi trường test, giải mã phần payload *tại máy mình* (không dán vào trang web lạ). `aud` là gì? Hạn bao lâu? Có gì thừa không?

## 9. Self-check — Explain-back
1. OAuth2 giải quyết gì, OIDC thêm gì?
2. PKCE chặn kiểu tấn công nào?
3. Vì sao implicit bị bỏ?
4. Gửi `id_token` cho API sai ở đâu?
5. Khi nào RBAC không đủ?

## 10. Cheatsheet 1 trang
- Có người: code + PKCE + state + nonce. Máy: client credentials.
- API kiểm tra: chữ ký, `iss`, `aud`, `exp`, scope, rồi **chủ sở hữu**.
- Access 5–15 phút, refresh xoay vòng.
- SPA nhạy cảm → BFF.
- Một web app đơn → session.

## 11. Tài liệu tham khảo
- [RFC 6749](https://www.rfc-editor.org/rfc/rfc6749) (OAuth2), [RFC 7636](https://www.rfc-editor.org/rfc/rfc7636) (PKCE), [RFC 9700](https://www.rfc-editor.org/rfc/rfc9700) (Security BCP).
- [OpenID Connect Core](https://openid.net/specs/openid-connect-core-1_0.html).
- [Spring Security — Resource Server JWT](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html).
- Aaron Parecki — [OAuth 2.0 Simplified](https://www.oauth.com/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
