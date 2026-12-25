---
id: SEC-01
title: "OWASP Top 10 cho backend"
domain: 01-software-engineering/security
phase: Y1Q4
kind: lesson
status: draft
prerequisites: []
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# SEC-01 · OWASP Top 10 cho backend

> **TL;DR** — OWASP Top 10 là danh sách mười *nhóm* rủi ro phổ biến nhất của ứng dụng web, không phải checklist để "đạt chuẩn".
> - Đứng đầu là **broken access control**: hệ thống biết bạn là ai nhưng quên hỏi *bạn có được đụng vào thứ này không*.
> - **IDOR**: đổi `/orders/1001` thành `/orders/1002` và thấy đơn của người khác. Framework không tự chặn được, vì chỉ bạn biết ai sở hữu cái gì.
> - Phòng bằng cách đưa quyền sở hữu vào **câu query**, mặc định từ chối, và test bằng *hai* tài khoản.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Application Security |

**Phạm vi bắt buộc**
- từng mục với ví dụ Java
- broken access control (IDOR)
- security misconfiguration
- vulnerable components

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- IDOR là gì và phòng thế nào? → §3.2
- Vì sao broken access control đứng đầu? → §3.1

**Ý tưởng lab / demo**
- App mẫu cố ý có lỗ hổng IDOR + misconfig, tìm và sửa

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

## 🗓️ Lộ trình học bài này (2–3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1, E2 | tìm được IDOR trong 5 controller cho trước |
| 2 (75') | §3.3–§4 | E3, E4 | gắn được mỗi mục Top 10 với một đoạn code Java |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | tìm và vá đủ lỗ hổng của app mẫu, có test giữ lại |

**Hướng tiếp cận:** đọc code bằng con mắt của người *muốn* làm sai. Với mỗi tham số từ client, hỏi: "nếu tôi đổi nó thành của người khác thì sao?".

> Chỉ thử các kỹ thuật trong nhóm bài này trên ứng dụng của chính bạn hoặc môi trường được phép bằng văn bản.

## 1. Vấn đề: tại sao phải biết cái này?

```java
@GetMapping("/api/invoices/{id}")
public Invoice get(@PathVariable long id) { return invoiceRepository.findById(id).orElseThrow(); }
```
Có đăng nhập, có HTTPS, có Spring Security. Bất kỳ khách nào cũng tải được *mọi* hóa đơn bằng một vòng lặp từ 1 tới 200.000. Công cụ quét tự động thường bỏ qua: response là 200 hợp lệ, không có gì "lạ". Đây là loại lỗ hổng tốn ít kỹ năng nhất để khai thác và gây rò rỉ dữ liệu nhiều nhất.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** tòa nhà văn phòng. Lễ tân kiểm tra thẻ (authentication). Nhưng mỗi *phòng* phải có khóa riêng (authorization). Nhiều hệ thống chỉ có lễ tân.

```mermaid
flowchart LR
    R[Request] --> A{"Là ai?<br/>(401)"}
    A --> B{"Vai trò được dùng<br/>chức năng này? (403)"}
    B --> C{"Được đụng vào<br/>BẢN GHI này?"}
    C --> D[Xử lý]
    C -.->|"bước hay bị quên"| X((IDOR))
```
**Chỗ ẩn dụ không còn đúng:** phòng thật nhìn thấy cửa. Trong API, "cửa" không tồn tại nếu lập trình viên không viết ra, và không có gì nhắc là nó thiếu.

## 3. Cơ chế bên trong

### 3.1 Vì sao broken access control đứng đầu?
1. **Không có mặc định an toàn.** SQL injection đã có `PreparedStatement`, XSS đã có template tự escape. Quyền sở hữu thì framework không biết.
2. **Nằm rải khắp nơi:** mỗi endpoint mới là một cơ hội quên.
3. **Công cụ khó phát hiện:** cần hiểu nghiệp vụ và cần hai tài khoản.
4. **Test thường chỉ thử đường đúng**, bằng một người dùng.
5. **Tách frontend/API** làm người ta tưởng "nút đã ẩn" là đã chặn.

Ở OWASP 2021, trung bình 3,81% ứng dụng được kiểm tra có dạng lỗi này, với hơn 318.000 lần xuất hiện: nhiều nhất trong các nhóm. Bản 2025 vẫn giữ nó ở vị trí số một.

### 3.2 IDOR là gì và phòng thế nào?
**Insecure Direct Object Reference:** dùng định danh do client gửi để lấy đối tượng mà không kiểm tra quyền trên *đối tượng đó*.

Biến thể hay bị sót:
- id trong *body*: `{"accountId": 77, "amount": …}`;
- id lồng nhau: `/users/5/orders/9` kiểm tra user 5 nhưng không kiểm tra đơn 9 thuộc user 5;
- **mass assignment**: client gửi thêm `"role": "ADMIN"` hoặc `"ownerId"`;
- export, tải file, webhook, GraphQL, API nội bộ "chỉ app mobile gọi";
- thao tác theo lô: kiểm tra phần tử đầu tiên.

**Phòng, theo thứ tự ưu tiên:**
1. Lấy danh tính từ *token/session*, không bao giờ từ tham số.
2. Đưa điều kiện sở hữu vào query: `WHERE id = ? AND owner_id = ?`. Không có dòng → **404** (403 xác nhận đối tượng có tồn tại).
3. Mặc định từ chối: endpoint không khai báo quyền thì chặn.
4. DTO riêng cho đầu vào, chỉ có trường được phép sửa.
5. Lớp thứ hai: PostgreSQL row-level security.

UUID thay id tăng dần làm khó đoán, **không** phải kiểm soát quyền: UUID lộ qua URL chia sẻ, log, API khác.

### 3.3 Mười nhóm, nhìn từ Java
Theo bản **2021** (bản phổ biến trong tài liệu), kèm thay đổi ở bản 2025:

| 2021 | Dấu hiệu trong code Java | Phòng |
| :--- | :--- | :--- |
| A01 Broken access control | `findById(id)` trần; SSRF nay gộp vào đây (2025) | §3.2 |
| A02 Cryptographic failures | MD5/SHA-1 cho mật khẩu; `AES/ECB`; HTTP trần | bcrypt/Argon2, AES-GCM, TLS |
| A03 Injection | nối chuỗi SQL, `Runtime.exec` | [SEC-04](../04-injection-xss-csrf/README.md) |
| A04 Insecure design | đặt lại mật khẩu bằng câu hỏi bí mật; không giới hạn số lần thử | [SEC-06](../06-threat-modeling/README.md) |
| A05 Security misconfiguration | actuator mở, stack trace trả ra ngoài, mật khẩu mặc định | §3.4 |
| A06 Vulnerable components | Log4j 2.14, Struts cũ | §3.5 |
| A07 Authentication failures | session không đổi sau đăng nhập, không chống dò mật khẩu | [SEC-02](../02-authn-authz-oauth2-oidc/README.md) |
| A08 Integrity failures | `ObjectInputStream` với dữ liệu lạ; pipeline tải plugin không khóa phiên bản | không deserialize Java; ký artifact |
| A09 Logging failures | không log đăng nhập sai; log cả mật khẩu | audit log có cấu trúc |
| A10 SSRF | `restTemplate.getForObject(userUrl)` | allowlist, chặn IP nội bộ |

Bản 2025 nâng misconfiguration lên thứ hai, mở rộng A06 thành *software supply chain failures*, và thêm nhóm *mishandling of exceptional conditions* (lỗi thì lại **cho qua**).

### 3.4 Security misconfiguration
Các mặc định nguy hiểm hay gặp trong hệ Java:
- `management.endpoints.web.exposure.include=*`: `/actuator/heapdump` là toàn bộ RAM: token, mật khẩu, dữ liệu khách. `/actuator/env` lộ cấu hình.
- `server.error.include-stacktrace=always`.
- CORS `*` hoặc phản chiếu `Origin` cùng `allowCredentials`.
- JBoss/WildFly: management console 9990 mở ra ngoài; `ExampleDS`, app mẫu còn đó.
- H2 console, Swagger UI ở production.
- Bucket, Redis, Elasticsearch không mật khẩu.

### 3.5 Vulnerable components
Log4Shell (CVE-2021-44228, 12/2021): ghi *một chuỗi* vào log đủ để chạy code từ xa. Nhiều đội mất nhiều ngày chỉ để trả lời "ta có dùng Log4j ở đâu không?".

Cần: danh sách thành phần (SBOM), quét trong CI ([CICD-06](../../../02-devops-and-cloud/ci-cd-pipelines/06-supply-chain-security/README.md)), cập nhật tự động nhỏ và đều, quy trình vá khẩn. Phụ thuộc bắc cầu cũng tính: `mvn dependency:tree`.

## 4. Code minh họa

### 4.1 Sai → đúng
```java
// ❌ tin client về cả "tôi là ai" lẫn "cái này của ai"
@PutMapping("/api/orders/{id}")
public Order update(@PathVariable long id, @RequestBody Order order) { return repository.save(order); }
```
```java
record UpdateOrderRequest(@NotBlank String shippingAddress) {}       // chỉ trường được phép sửa

@PutMapping("/api/orders/{id}")
public OrderView update(@PathVariable long id, @Valid @RequestBody UpdateOrderRequest body,
                        @AuthenticationPrincipal CurrentUser user) {
    Order order = repository.findByIdAndCustomerId(id, user.customerId())
            .orElseThrow(OrderNotFound::new);                         // 404 cho cả "không có" lẫn "không phải của bạn"
    order.changeShippingAddress(body.shippingAddress());
    return OrderView.from(order);
}
```

### 4.2 Mặc định từ chối
```java
http.authorizeHttpRequests(rules -> rules
        .requestMatchers("/actuator/health").permitAll()
        .requestMatchers("/api/admin/**").hasRole("ADMIN")
        .requestMatchers("/api/**").authenticated()
        .anyRequest().denyAll());
```

### 4.3 Test hai người dùng
```java
@Test
void khachKhongXemDuocDonCuaNguoiKhac() throws Exception {
    long orderOfAn = createOrderAs("an");
    mvc.perform(get("/api/orders/{id}", orderOfAn).with(user("binh"))).andExpect(status().isNotFound());
}
```
Tự động hóa: liệt kê mọi endpoint có `{id}` từ `RequestMappingHandlerMapping`, và làm build đỏ nếu endpoint nào chưa có test hai người dùng.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| 404 thay 403 | không cho đối thủ đếm số đơn | không phân biệt được "không có" và "không được xem" |
| Điều kiện trong query | không ai quên được bước `if` | không có khoảng giữa nạp và kiểm tra |
| `denyAll` ở cuối | endpoint mới không vô tình mở | lỗi cấu hình thành lỗi thấy được |

### 4.4 Legacy corner
Struts/JSP: quyền thường chỉ kiểm tra ở *menu*. Gõ thẳng URL `.do` là vào được. Bước đầu: một `Filter` với bảng `URL → vai trò`, URL không có trong bảng thì chặn và ghi log. Rồi thêm `AND branch_code = ?` vào các DAO nhận id từ request. `web.xml`: kiểm tra `<http-method>` trong `security-constraint`: liệt kê GET, POST nghĩa là *HEAD, PUT… không bị chặn*.

## 5. Quan sát & đo đạc
- Đếm 403/404 theo người dùng: một tài khoản có 300 lần 404 trên `/orders/{id}` trong 5 phút là đang dò.
- Log mọi quyết định từ chối: ai, đối tượng nào, từ đâu.
- Tỉ lệ endpoint có test hai người dùng.

## 6. Trade-offs & khi nào KHÔNG dùng
Top 10 là điểm bắt đầu; cần yêu cầu kiểm được thì dùng **OWASP ASVS**. Có riêng OWASP *API* Security Top 10, sát với backend hơn. Đừng dồn công vào mục ít liên quan (deserialization khi không dùng) trong khi chưa rà IDOR.

## 7. Cạm bẫy production
1. **`@PreAuthorize("hasRole('USER')")` rồi coi là xong** — vai trò không nói gì về *bản ghi*.
2. **`@PreAuthorize` trên method gọi nội bộ (`this.`)** — proxy bị bỏ qua, không kiểm tra gì.
3. **Quyền kiểm tra ở gateway thôi** — ai gọi thẳng service là qua.
4. **Cache response theo URL** — người sau nhận dữ liệu người trước ([ARCH-06](../../backend-architecture/06-redis-caching-strategies/README.md)).
5. **Endpoint export/báo cáo** quên bộ lọc tổ chức.

## 8. Liên hệ thực tế công việc
- Đăng nhập tài khoản thử A, lấy một id của B, gọi 10 API của hệ mình *trên môi trường test*. Ghi lại kết quả và báo đội.

## 9. Self-check — Explain-back
1. IDOR là gì, cho ba biến thể ngoài path variable.
2. Vì sao framework không tự chặn được?
3. Vì sao UUID không phải kiểm soát quyền?
4. Vì sao `/actuator/heapdump` nguy hiểm?
5. Vì sao trả 404 thay vì 403?

## 10. Cheatsheet 1 trang
- Mỗi request: là ai → được dùng chức năng → được đụng *bản ghi*.
- `findByIdAndOwner`, danh tính từ token, DTO riêng.
- `anyRequest().denyAll()`; test hai người dùng.
- Actuator: chỉ `health`, cổng quản trị riêng.
- SBOM + quét + cập nhật đều.

## 11. Tài liệu tham khảo
- [OWASP Top 10:2021](https://owasp.org/Top10/2021/) và [2025](https://owasp.org/Top10/2025/).
- [OWASP API Security Top 10](https://owasp.org/API-Security/editions/2023/en/0x11-t10/).
- [Cheat Sheet — IDOR Prevention](https://cheatsheetseries.owasp.org/cheatsheets/Insecure_Direct_Object_Reference_Prevention_Cheat_Sheet.html), [Authorization](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html).
- [PortSwigger Web Security Academy](https://portswigger.net/web-security/access-control) (lab luyện tập hợp pháp).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
