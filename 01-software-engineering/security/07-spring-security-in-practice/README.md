---
id: SEC-07
title: "Spring Security thực hành: filter chain, resource server, phân quyền"
domain: 01-software-engineering/security
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [SEC-02, SEC-03, ARCH-02]
related_lessons: [SEC-01, SEC-04, ARCH-02, ARCH-05]
related_existing: [01-software-engineering/concept-decisions/session-vs-cookie-vs-token.md]
last_updated: 2026-12-28
---

# SEC-07 · Spring Security thực hành: filter chain, resource server, phân quyền

> **TL;DR** — Spring Security là một chuỗi **servlet filter** chạy *trước* controller, cộng với một **proxy** quanh method.
> - Request đi qua **đúng một** `SecurityFilterChain`: chain đầu tiên khớp URL. Thứ tự sai là lỗ hổng.
> - 401 = chưa biết bạn là ai. 403 = biết rồi, không cho. Cả hai thường do filter trả, controller chưa từng chạy.
> - Resource server phải kiểm tra chữ ký, `iss`, `exp` **và `aud`**. Spring không tự kiểm tra `aud` nếu bạn không cấu hình.
> - Scope và role chặn theo *chức năng*. Quyền trên *từng bản ghi* phải tự viết; thiếu nó là lỗ hổng số một của API (BOLA).
> - `@PreAuthorize` là proxy: gọi `this.x()` thì bị bỏ qua. Lab: người thường xóa sạch dữ liệu qua đường này.
> - Kết thúc mọi cấu hình bằng `anyRequest().denyAll()` hoặc `authenticated()`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Application Security |
| **Tiên quyết** | [SEC-02](../02-authn-authz-oauth2-oidc/README.md), [SEC-03](../03-jwt-pitfalls/README.md), [ARCH-02](../../backend-architecture/02-bean-lifecycle-proxies/README.md) |

**Phạm vi bắt buộc**
- đường đi của request qua SecurityFilterChain
- nhiều chain, thứ tự, deny by default
- resource server: decoder, validator, converter
- phân quyền theo URL, theo method, theo bản ghi
- SecurityContext và thread
- 401 vs 403, test bảo mật

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao request trả 403 mà không có log nào trong controller? → §3.1
- Vì sao `@PreAuthorize` có đó mà không chặn? → §3.5
- Đã có scope `orders:read`, vì sao vẫn lộ đơn của người khác? → §3.4

**Ý tưởng lab / demo**
- API đơn hàng với JWT ký thật; mỗi cạm bẫy một test

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (75') | §1–§3.3 | E1, E2; chạy `AuthenticationTest` | nhìn mã 401/403 và nói được filter nào trả |
| 2 (75') | §3.4–§3.7 | E3, E4; chạy `AuthorizationTest` | viết được luật theo bản ghi và test nhánh từ chối |
| 3 (cuối tuần) | §4–§8 | E5–E8 | thêm được đăng nhập và phân quyền vào Project 1 |

**Hướng tiếp cận:** đừng chép cấu hình trên mạng rồi thử tới khi hết 403. Với mỗi dòng cấu hình, hỏi: *bỏ dòng này thì ai làm được gì?* và viết test cho câu trả lời đó.

## 1. Vấn đề: tại sao phải biết cái này?

Ba lỗi, đều do người biết OAuth2 nhưng không biết Spring Security chạy thế nào:

- API đơn hàng yêu cầu đăng nhập, có scope. Một khách đổi `/orders/1` thành `/orders/2` và đọc được đơn của người khác.
- `@PreAuthorize("hasRole('ADMIN')")` đặt trên method xóa. Job và một method khác trong cùng class gọi thẳng vào, không ai bị chặn.
- Đội thêm chain riêng cho `/actuator` nhưng quên `@Order` và `securityMatcher`. Ứng dụng may mắn không khởi động được; nếu khởi động được thì một trong hai chain sẽ không bao giờ chạy.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** tòa nhà có nhiều cổng. Bạn đi vào **cổng đầu tiên** ghi đúng nơi bạn cần đến và chỉ qua các trạm của cổng đó. Trạm giữa kiểm tra giấy tờ, trạm cuối so với danh sách được phép. Vào trong rồi, một số phòng còn có bảo vệ riêng ở cửa.

```mermaid
flowchart LR
    R[Request] --> P["FilterChainProxy: chọn chain ĐẦU TIÊN khớp"]
    P -->|"/public/**"| C1["Chain 1: permitAll"]
    P -->|còn lại| B["BearerTokenAuthenticationFilter: giải mã JWT"]
    B -->|sai token| E1[401]
    B --> X["ExceptionTranslationFilter"]
    X --> A["AuthorizationFilter: luật theo URL"]
    A -->|không đủ quyền| E2["401 nếu ẩn danh, 403 nếu đã đăng nhập"]
    A --> D[DispatcherServlet → Controller]
    D --> M["Proxy @PreAuthorize → Service"]
    M --> L["OrderPolicy: luật theo bản ghi"]
```

**Chỗ ẩn dụ không còn đúng:** bảo vệ ở cửa phòng chỉ đứng ở *cửa chính*. Người đã ở trong phòng đi sang góc khác của cùng phòng (`this.method()`) thì không gặp ai.

## 3. Cơ chế bên trong

### 3.1 Đường đi của request

Container servlet chỉ biết một filter tên `springSecurityFilterChain`. Nó ủy quyền cho `FilterChainProxy`, nơi chọn chain và chạy các filter của chain đó. Lab in ra 13 filter của chain API; năm cái đáng nhớ:

| Filter | Việc |
| :--- | :--- |
| `SecurityContextHolderFilter` | nạp ngữ cảnh, và **dọn sạch** khi request xong |
| `BearerTokenAuthenticationFilter` | lấy header `Authorization`, giải mã, đặt `Authentication` |
| `AnonymousAuthenticationFilter` | chưa ai đăng nhập thì gắn người dùng ẩn danh |
| `ExceptionTranslationFilter` | biến exception bảo mật ở *phía sau nó* thành 401/403 |
| `AuthorizationFilter` | luôn đứng cuối; áp luật `authorizeHttpRequests` |

Vì vậy 403 mà không có log trong controller là bình thường: request chưa bao giờ tới đó. Muốn biết ai chặn, bật `logging.level.org.springframework.security=TRACE`.

### 3.2 Nhiều chain: thứ tự là an ninh

```java
@Bean @Order(1)
SecurityFilterChain publicChain(HttpSecurity http) throws Exception {
    return http.securityMatcher("/public/**")…build();
}
@Bean @Order(2)
SecurityFilterChain apiChain(HttpSecurity http) throws Exception { … }
```

- `securityMatcher` chọn **chain**. `requestMatchers` chọn **luật bên trong chain**. Nhầm hai cái này là lỗi phổ biến nhất.
- Không có `securityMatcher` nghĩa là khớp mọi URL. Chain như vậy phải đứng cuối.
- Trong một chain, luật cũng xét từ trên xuống, **khớp đầu tiên thắng**: `/orders/**` đặt trước `/orders/admin/**` thì luật sau vô dụng.
- **Deny by default:** `anyRequest().denyAll()`. Lab có endpoint `/reports/revenue` mà người viết quên khai báo quyền: nó trả 403, kể cả với quản lý. Với `permitAll()` ở cuối, nó đã lộ.

### 3.3 Resource server: từ chuỗi JWT tới `Authentication`

Ba mảnh ghép:

1. **`JwtDecoder`** kiểm tra chữ ký bằng khóa công khai (tải từ JWKS của `issuer-uri`, có cache) rồi chạy các **validator**.
2. **Validator** mặc định: `exp`, `nbf` (cho lệch **60 giây**) và `iss` khi cấu hình `issuer-uri`. **`aud` thì không**: phải đặt `spring.security.oauth2.resourceserver.jwt.audiences`, hoặc tự thêm. Gọi `setJwtValidator(...)` sẽ *thay thế* bộ mặc định, dễ vô tình tắt luôn kiểm tra hạn.
3. **`JwtAuthenticationConverter`** biến claim thành quyền. Mặc định chỉ đọc `scope`/`scp`, thêm tiền tố `SCOPE_`. Vai trò của Keycloak nằm trong `realm_access.roles` nên bị bỏ qua nếu bạn không viết converter.

```yaml
spring.security.oauth2.resourceserver.jwt:
  issuer-uri: https://auth.example.com/realms/shop
  audiences: order-api
```

Lab gửi token *ký đúng* nhưng cấp cho `survey-app`: bị 401 nhờ kiểm tra `aud`. Thiếu nó, mọi ứng dụng cùng realm đều gọi được API của bạn. Token hết hạn 30 giây vẫn được nhận (200), 120 giây thì 401: biên lệch đồng hồ là có thật.

**`hasRole("X")` = `hasAuthority("ROLE_X")`.** Viết `hasRole("ROLE_X")` hoặc quên tiền tố trong converter cho ra 403 khó hiểu.

### 3.4 Ba tầng phân quyền

| Tầng | Câu hỏi | Đặt ở |
| :--- | :--- | :--- |
| URL | ứng dụng này được gọi nhóm API này không? (scope) | `authorizeHttpRequests` |
| Method | người này có chức năng này không? (role) | `@PreAuthorize` |
| **Bản ghi** | người này có quyền với *đơn này* không? | code nghiệp vụ, có dữ liệu trong tay |

Thiếu tầng ba là **BOLA/IDOR** (Broken Object Level Authorization), đứng đầu OWASP API Security Top 10 2023. Lab: An, có scope hợp lệ, đọc được đơn của Bình qua `/orders/insecure/2` (200). Bản đúng trả **404**, không phải 403, để không tiết lộ đơn số 2 có tồn tại.

Với danh sách, hãy đưa điều kiện vào câu query (`where owner_id = :me`). Lọc sau khi đọc (`@PostFilter`) nạp dữ liệu của người khác lên trước rồi mới bỏ, và làm hỏng phân trang.

### 3.5 Vì sao `@PreAuthorize` có đó mà không chặn?

1. Thiếu `@EnableMethodSecurity`: annotation chỉ là chú thích, không cảnh báo gì.
2. **Self-invocation:** `nightlyCleanup()` gọi `purge()` qua `this`, không qua proxy ([ARCH-02](../../backend-architecture/02-bean-lifecycle-proxies/README.md)). Lab: người không có quyền xóa được cả 3 đơn.
3. Method `private`/`final`, hoặc object tự `new`.
4. `@PostAuthorize` trên method *ghi*: kiểm tra chạy sau khi đã ghi. Chỉ rollback nếu có transaction bao ngoài.

Phòng bằng test: mỗi method nhạy cảm có một test *bị từ chối*. Test "được phép" vẫn xanh khi bảo vệ biến mất.

### 3.6 SecurityContext và thread

`SecurityContextHolder` mặc định dùng `ThreadLocal`. Chuyển việc sang thread khác (`@Async`, `CompletableFuture`, executor tự tạo) thì người dùng biến mất. Lab: thread mới thấy `null`.

- Bọc executor bằng `DelegatingSecurityContextExecutorService` (xem `solutions/`): mang ngữ cảnh theo task và dọn khi xong.
- Đừng dùng `MODE_INHERITABLETHREADLOCAL` với pool: thread của pool giữ mãi người dùng đầu tiên.
- Tốt hơn: truyền `userId` như một **tham số** vào lớp nghiệp vụ. Job chạy đêm và message từ Kafka không có người đăng nhập, nên lớp đó không nên phụ thuộc ThreadLocal.

### 3.7 CSRF, CORS, session

- **CSRF** tấn công được vì trình duyệt *tự gửi* cookie. API chỉ nhận header `Authorization: Bearer` do code tự gắn thì tắt được. Dùng cookie (kể cả JWT trong cookie) thì **phải bật** ([SEC-04](../04-injection-xss-csrf/README.md)).
- **CORS** không bảo vệ API: nó *nới* luật của trình duyệt. `curl` không quan tâm. Cấu hình qua `http.cors(...)` để preflight `OPTIONS` được xử lý trước bước xác thực.
- `STATELESS`: không tạo session, mỗi request tự mang token. Đánh đổi: không thu hồi ngay được ([SEC-03](../03-jwt-pitfalls/README.md)).

### 3.8 401, 403 và 500

`ExceptionTranslationFilter` chỉ thấy exception **lọt ra khỏi** MVC. Nếu bạn có `@ExceptionHandler(Exception.class)`, nó nuốt `AccessDeniedException` ném từ service và trả **500**. Lab chứng minh: cùng một người, bị chặn ở service thì 500, bị chặn ở URL thì vẫn 403. Cách sửa: thêm handler riêng cho `AccessDeniedException` (trả 403 hoặc ném lại), đặt cạnh handler chung.

## 4. Code minh họa

```java
@PreAuthorize("hasRole('MANAGER')")                       // thô: chức năng
public Order approve(long id, Authentication user) {
    Order order = load(id);
    if (!policy.canApprove(user, order))                  // mịn: bản ghi
        throw new AccessDeniedException("order " + id);
    …
}

public boolean canApprove(Authentication user, Order order) {
    return isManagerOf(user, order)                       // đúng chi nhánh
        && order.amount() <= MANAGER_LIMIT                // trong hạn mức
        && !order.ownerId().equals(user.getName());       // không tự duyệt
}
```

`OrderPolicy` là class thường: unit test được mọi nhánh mà không cần HTTP. Luật này *không* nằm trong token, vì hạn mức và chi nhánh có thể đổi trong lúc token còn hạn.

### 4.1 Legacy corner (Java 7 / JBoss)

- JAAS và `security-constraint` trong `web.xml` ứng với tầng URL; `@RolesAllowed` trên EJB ứng với tầng method, và **cũng bị bỏ qua khi gọi nội bộ**.
- `security-constraint` chỉ liệt kê `GET`, `POST` thì `HEAD` hoặc method lạ lọt qua: bỏ hẳn `<http-method>` để áp cho tất cả.
- Tầng bản ghi luôn phải tự viết, ở mọi thời đại. Đó là nơi đáng rà soát nhất trong hệ cũ.

## 5. Quan sát & đo đạc

- `FilterChainProxy.getFilterChains()` in ra chain và filter thật (test `printFilterChains`). Đưa vào test để biết khi ai đó làm đổi số chain.
- `logging.level.org.springframework.security=TRACE`: thấy từng filter và luật nào từ chối.
- Metric: tỷ lệ 401 và 403 theo endpoint. 401 tăng vọt: khóa xoay hoặc đồng hồ lệch. Nhiều 404 liên tiếp trên `/orders/{id}` từ một người: đang dò id.
- Log quyết định từ chối kèm `sub` và id bản ghi. **Không** log token.

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Luật theo URL | tập trung, dễ kiểm toán | không biết dữ liệu | scope, vùng công khai |
| `@PreAuthorize` | sát code | bẫy proxy, biểu thức chuỗi khó refactor | vai trò |
| Policy class | rõ, test nhanh | phải nhớ gọi | luật theo bản ghi |
| Row-Level Security của DB | không quên được | khó debug, phải truyền user vào session DB | multi-tenant |
| Kiểm tra ở API gateway | chặn sớm | gateway bị vòng qua là hết | **thêm** lớp, không thay lớp trong service |

## 7. Cạm bẫy production

1. **BOLA** — đổi id trên URL đọc được dữ liệu người khác → chỉ kiểm tra scope → policy theo bản ghi, điều kiện trong query.
2. **Không kiểm tra `aud`** — token của ứng dụng khác dùng được → tưởng đúng chữ ký là đủ → `audiences`.
3. **`permitAll` ở luật cuối** — endpoint mới tự động công khai → `denyAll`.
4. **Tắt CSRF theo mẫu trên mạng trong khi dùng cookie** — bị gửi lệnh thay người dùng → chỉ tắt khi dùng Bearer.
5. **Handler bắt mọi exception** — 403 thành 500, cảnh báo giả giữa đêm → handler riêng cho lỗi bảo mật.
6. **Test bằng `@WithMockUser` là đủ** — converter sai mà test vẫn xanh → bỏ qua cả decoder → có ít nhất một nhóm test dùng token ký thật như lab.
7. **`web.ignoring()`** — mất cả header bảo mật, và mẫu URL rộng làm hở endpoint → dùng `permitAll`.

## 8. Liên hệ thực tế công việc

Tuần này: lấy 5 endpoint có `{id}` trong hệ bạn đang làm (ở môi trường test, với tài khoản được cấp cho bạn). Đăng nhập người A, gọi id của người B. Ghi kết quả vào bảng. Nếu có cái trả dữ liệu, báo theo quy trình bảo mật của công ty, đừng đăng lên kênh chung.

## 9. Self-check — Explain-back

1. Request qua những bước nào từ socket tới controller? 401 và 403 sinh ở đâu?
2. `securityMatcher` khác `requestMatchers` thế nào? Hai chain cùng khớp thì sao?
3. Kể những gì resource server phải kiểm tra trong JWT, cái nào Spring không làm sẵn?
4. Ba tầng phân quyền là gì, và lỗi nào xảy ra khi thiếu tầng cuối?
5. Kể ba lý do `@PreAuthorize` không có tác dụng.

## 10. Cheatsheet 1 trang

- Một request, một chain: cái đầu tiên khớp. Chain rộng đứng cuối.
- `anyRequest().denyAll()`.
- `issuer-uri` + `audiences` + converter cho role.
- `hasRole("X")` ↔ quyền `ROLE_X`; scope ↔ `SCOPE_x`.
- URL → method → bản ghi. Không thấy được thì trả 404.
- `this.x()` bỏ qua `@PreAuthorize`. ThreadLocal không đi theo thread.
- Mỗi luật có một test *bị từ chối*.

## 11. Tài liệu tham khảo

- [Spring Security Reference — Architecture](https://docs.spring.io/spring-security/reference/servlet/architecture.html), [OAuth2 Resource Server JWT](https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html), [Method Security](https://docs.spring.io/spring-security/reference/servlet/authorization/method-security.html).
- [OWASP API Security Top 10 2023](https://owasp.org/API-Security/editions/2023/en/0x11-t10/) — API1: BOLA.
- [OWASP Authorization Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html).
- [RFC 9068](https://www.rfc-editor.org/rfc/rfc9068) — JWT Profile for OAuth 2.0 Access Tokens, phần `aud`.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
