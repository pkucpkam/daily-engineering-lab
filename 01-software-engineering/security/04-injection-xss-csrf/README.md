---
id: SEC-04
title: "Injection, XSS, CSRF"
domain: 01-software-engineering/security
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [SEC-03]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# SEC-04 · Injection, XSS, CSRF

> **TL;DR** — Injection xảy ra khi **dữ liệu được hiểu thành lệnh**. Cách chữa chung: giữ hai thứ tách nhau.
> - **SQL:** tham số `?`. Nhưng `?` chỉ thay được *giá trị*; tên cột, `ASC/DESC` phải qua **allowlist**.
> - **Lệnh OS:** không qua shell, truyền mảng tham số; tốt nhất là đừng gọi.
> - **XSS:** escape *lúc xuất ra*, đúng theo ngữ cảnh (HTML, thuộc tính, JS, URL). CSP là lưới thứ hai.
> - **CSRF:** trình duyệt tự gửi cookie. `SameSite=Lax` chặn phần lớn, chưa đủ cho thao tác quan trọng.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Application Security |
| **Tiên quyết** | [SEC-03](../03-jwt-pitfalls/README.md) |

**Phạm vi bắt buộc**
- SQL injection (kể cả trong JDBC thuần và ORDER BY động)
- command injection
- XSS
- CSRF và SameSite cookie

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- PreparedStatement có chặn được injection trong ORDER BY không? → §3.2
- CSRF còn cần khi dùng SameSite=Lax? → §3.6

**Ý tưởng lab / demo**
- Endpoint JDBC thuần bị SQL injection, khai thác và sửa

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
| 1 (60') | §1–§3.3 | E1, E2, [lab/](./lab/README.md) | khai thác và vá được endpoint JDBC có lỗi |
| 2 (75') | §3.4–§4 | E3, E4 | giải thích được vì sao XSS vượt qua token CSRF |
| 3 | §5–§8 | E5–E8 | rà được một module cũ tìm chuỗi SQL ghép |

**Hướng tiếp cận:** với mỗi loại, tự hỏi *ai là trình thông dịch* (DB, shell, trình duyệt) và *nó phân biệt lệnh với dữ liệu bằng gì*. Cả bốn lỗi là một lỗi.

## 1. Vấn đề: tại sao phải biết cái này?

```java
String sql = "SELECT * FROM orders WHERE customer_id = " + customerId + " ORDER BY " + sort;
```
`sort` đến từ URL. Lập trình viên đã dùng `PreparedStatement` cho mọi chỗ khác và nghĩ mệnh đề `ORDER BY` "chỉ là tên cột". Kẻ tấn công gửi một biểu thức `CASE` và, từng ký tự một, đọc được bảng mật khẩu, chỉ bằng cách xem *thứ tự* kết quả đổi hay không.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** đọc chính tả. "Viết: *Kính gửi ông An, xuống dòng, xóa hết trang trước*". Người chép không biết phần nào là nội dung, phần nào là chỉ dẫn.

```mermaid
flowchart LR
    D[Dữ liệu người dùng] --> J{"Ghép vào lệnh?"}
    J -->|"ghép chuỗi"| X["Trình thông dịch đọc<br/>dữ liệu như LỆNH ❌"]
    J -->|"kênh riêng: ?, mảng tham số, escape"| O["Luôn là dữ liệu ✅"]
```
**Chỗ ẩn dụ không còn đúng:** người chép có thể hỏi lại khi thấy lạ. Trình thông dịch thì không.

## 3. Cơ chế bên trong

### 3.1 SQL injection và vì sao `?` an toàn
Với tham số, DB *phân tích câu lệnh trước*, thành cây cú pháp cố định; giá trị gửi sau, qua kênh riêng, chỉ có thể rơi vào ô giá trị. Dấu nháy trong đó chỉ là ký tự.

Tự escape bằng `replace("'", "''")` hỏng vì: số không nằm trong nháy, bảng mã, và chỉ cần quên *một* chỗ.

Các dạng khai thác: lộ trực tiếp (`UNION`), qua thông báo lỗi, **blind** (đúng/sai), theo thời gian (`pg_sleep`), và **second-order**: dữ liệu được lưu an toàn hôm nay, được ghép chuỗi ở báo cáo tháng sau.

ORM không miễn nhiễm: JPQL ghép chuỗi, `@Query(nativeQuery)` với SpEL, `Sort` không kiểm soát (`JpaSort.unsafe`), `${}` của MyBatis (`#{}` mới là tham số).

### 3.2 PreparedStatement có chặn được injection trong ORDER BY không?
**Không.** `?` chỉ đứng được ở chỗ của *giá trị*. Tên cột, tên bảng, `ASC/DESC` là cấu trúc câu lệnh.
- `ORDER BY ?` với `"price"`: DB sắp theo *hằng số* `'price'`, tức không sắp gì. Không lỗi, kết quả sai, và lập trình viên quay lại ghép chuỗi.
- Đúng: **allowlist** ánh xạ từ khóa của client sang cột của mình.

`LIMIT ?` thì được. `IN (?)` với danh sách: sinh đủ số `?`, hoặc `= ANY(?)` với mảng trong PostgreSQL. `LIKE ?`: an toàn với injection nhưng `%`, `_` của người dùng vẫn là ký tự đại diện: escape nếu cần.

### 3.3 Command injection
```java
Runtime.getRuntime().exec(new String[]{"sh", "-c", "convert " + fileName + " out.png"});   // fileName = "a.png; rm -rf ~"
```
Sửa theo thứ tự: dùng thư viện thay vì lệnh; `ProcessBuilder("convert", "--", fileName, "out.png")` không qua shell; tên file do *server* sinh. Lưu ý **argument injection**: `fileName = "-write /etc/x"` không cần shell vẫn nguy hiểm, nên có `--` và tên tự sinh.

Cùng họ: path traversal (`../../etc/passwd`): `base.resolve(name).normalize().startsWith(base)`; và XXE: tắt DTD trong parser XML.

### 3.4 XSS
| Loại | Đường đi |
| :--- | :--- |
| Stored | bình luận chứa script, lưu DB, chạy ở mọi người xem |
| Reflected | `?q=<script>` in lại trong trang |
| DOM-based | JS lấy `location.hash` gán `innerHTML`; server không thấy gì |

Hậu quả: script chạy *với danh tính nạn nhân*: đọc trang, gửi request, đổi email.

**Phòng:** escape lúc xuất, theo ngữ cảnh:

| Ngữ cảnh | Cần |
| :--- | :--- |
| `<p>…</p>` | escape HTML (`th:text`, `<c:out>`, JSX) |
| `value="…"` | escape + luôn có nháy |
| `href="…"` | thêm: chỉ cho `https:`, chặn `javascript:` |
| trong `<script>` | đừng; đưa qua `data-*` hoặc JSON riêng |
| người dùng được nhập HTML | **sanitize** bằng thư viện allowlist (OWASP Java HTML Sanitizer) |

Escape *lúc nhập* là sai: chưa biết sẽ xuất ra đâu, và dữ liệu lưu thành `&lt;`.

**CSP** `script-src 'self' 'nonce-…'`: script chèn vào không chạy dù lọt. Bật `Content-Security-Policy-Report-Only` trước.

API JSON: đặt `Content-Type: application/json` và `X-Content-Type-Options: nosniff`.

### 3.5 CSRF
Trình duyệt tự kèm cookie theo *đích*, không theo nơi phát ra. Trang `evil.example` có form tự submit tới `bank.example/transfer`: request mang cookie đăng nhập của bạn.

Chỉ xảy ra khi danh tính được gửi **tự động** (cookie, Basic auth). Token trong header `Authorization` do JS gắn: không có CSRF. Đó là lý do API thuần token tắt được CSRF, còn API dùng cookie thì *không*.

### 3.6 CSRF còn cần khi dùng SameSite=Lax không?
`Lax`: cookie không đi theo POST từ site khác; chỉ đi theo **điều hướng GET cấp cao nhất**. Phần lớn trình duyệt nay mặc định Lax. Chặn được đa số, còn hở:
1. **GET làm thay đổi dữ liệu** (`GET /delete?id=5`): link là đủ.
2. **"Same-site" rộng hơn "same-origin":** `blog.example.com` bị chiếm thì tấn công được `bank.example.com`.
3. Cookie *không ghi rõ* SameSite: Chrome cho POST trong 2 phút đầu sau khi đặt.
4. Trình duyệt cũ; hoặc bạn cần `SameSite=None` để nhúng/thanh toán.

**Kết luận:** Lax + token CSRF (hoặc kiểm tra `Origin`/`Sec-Fetch-Site`) cho mọi thao tác ghi dùng cookie. Spring Security bật sẵn; đừng tắt nếu chưa trả lời được "danh tính đi bằng gì?".

XSS **vượt qua** mọi biện pháp CSRF: script cùng origin đọc được token. Vá XSS trước.

## 4. Code minh họa

### 4.1 Sắp xếp động an toàn
```java
enum OrderSort {
    NEWEST("created_at DESC"), PRICE("total ASC"), PRICE_DESC("total DESC");
    final String clause;
    OrderSort(String clause) { this.clause = clause; }
}

List<Order> search(long customerId, String keyword, OrderSort sort, int limit) {
    String sql = "SELECT id, total FROM orders WHERE customer_id = ? AND note ILIKE ? ESCAPE '\\' ORDER BY "
            + sort.clause + ", id LIMIT ?";                 // chỉ chuỗi hằng của mình được ghép
    return jdbc.query(sql, ORDER_MAPPER, customerId, "%" + escapeLike(keyword) + "%", limit);
}

static String escapeLike(String s) { return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"); }
```
Spring MVC chuyển `?sort=PRICE` thành enum; giá trị lạ → 400.

### 4.2 Lưới thứ hai
```sql
REVOKE ALL ON SCHEMA public FROM shop_app;
GRANT SELECT, INSERT, UPDATE ON orders, order_item TO shop_app;   -- không DROP, không đọc bảng admin
ALTER ROLE shop_app SET statement_timeout = '5s';
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Enum cho sort | giao diện chỉ có ba kiểu sắp | không đường nào cho chuỗi lạ vào SQL |
| Role DB ít quyền | một lỗi không làm mất cả công ty | giới hạn thiệt hại |
| Token CSRF + Lax | không ai chuyển tiền hộ khách | hai lớp độc lập |

### 4.3 Legacy corner
JSP: `<%= request.getParameter("q") %>` là XSS chờ sẵn → `<c:out value="${param.q}"/>`. JDBC thuần: tìm `createStatement(` và `" + ` gần `SELECT|WHERE|ORDER`. Stored procedure *không tự an toàn*: `EXECUTE IMMEDIATE 'SELECT … ' || p_name` là injection bên trong DB; dùng `USING`. Struts 1/2: OGNL injection là nguồn của nhiều vụ lớn; cập nhật trước khi rà code.

## 5. Quan sát & đo đạc
- SAST trong CI: Semgrep, SpotBugs + FindSecBugs (`SQL_INJECTION_JDBC`).
- Log lỗi cú pháp SQL ở production: bình thường phải bằng 0. Một `syntax error at or near "'"` là ai đó đang thử.
- Báo cáo vi phạm CSP.

## 6. Trade-offs & khi nào KHÔNG dùng
WAF chặn được bot quét, không thay sửa code: luôn có cách viết khác. CSP nghiêm tốn công với trang nhiều script inline. Kiểm tra đầu vào (độ dài, định dạng) tốt cho chất lượng dữ liệu, *không* phải biện pháp chính chống injection: `O'Brien` là tên hợp lệ.

## 7. Cạm bẫy production
1. **Blacklist từ khóa** (`replace("SELECT","")`) — `SELSELECTECT`.
2. **`PreparedStatement` với chuỗi đã ghép** — `prepareStatement("… " + name)` không bảo vệ gì.
3. **`dangerouslySetInnerHTML` / `th:utext`** cho nội dung người dùng.
4. **Trả nguyên thông báo lỗi SQL** — giúp kẻ tấn công nhìn thấy cấu trúc.
5. **Tắt CSRF theo hướng dẫn trên mạng** cho app dùng cookie.

## 8. Liên hệ thực tế công việc
- Grep `createStatement`, `th:utext`, `innerHTML`, `Runtime.getRuntime().exec`, `csrf().disable()`. Mỗi kết quả: dữ liệu người dùng có tới được đây không?

## 9. Self-check — Explain-back
1. Bốn lỗi trong bài có chung gốc gì?
2. Vì sao `ORDER BY ?` không báo lỗi mà vẫn sai?
3. Vì sao escape lúc xuất, không lúc nhập?
4. API dùng header `Authorization` có cần token CSRF không? API dùng cookie thì sao?
5. Second-order injection là gì?

## 10. Cheatsheet 1 trang
- Giá trị → `?`. Cấu trúc → allowlist/enum.
- OS → thư viện, hoặc mảng tham số, tên file tự sinh.
- XSS → escape theo ngữ cảnh + CSP + HttpOnly.
- CSRF → cookie thì Lax + token; GET không đổi dữ liệu.
- DB role ít quyền; lỗi SQL ở production = điều tra.

## 11. Tài liệu tham khảo
- OWASP Cheat Sheets: [SQL Injection](https://cheatsheetseries.owasp.org/cheatsheets/SQL_Injection_Prevention_Cheat_Sheet.html), [XSS](https://cheatsheetseries.owasp.org/cheatsheets/Cross_Site_Scripting_Prevention_Cheat_Sheet.html), [CSRF](https://cheatsheetseries.owasp.org/cheatsheets/Cross-Site_Request_Forgery_Prevention_Cheat_Sheet.html), [OS Command](https://cheatsheetseries.owasp.org/cheatsheets/OS_Command_Injection_Defense_Cheat_Sheet.html).
- [MDN — SameSite cookies](https://developer.mozilla.org/en-US/docs/Web/HTTP/Reference/Headers/Set-Cookie#samesitesamesite-value), [CSP](https://developer.mozilla.org/en-US/docs/Web/HTTP/Guides/CSP).
- [Spring Security — CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
