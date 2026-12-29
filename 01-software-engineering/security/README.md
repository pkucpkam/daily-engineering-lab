# Application Security

Bảo mật ứng dụng cho backend engineer: OWASP, OAuth2/OIDC, JWT, injection, secret, threat modeling.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** nhìn một tính năng và chỉ ra cách lạm dụng nó, sửa các lỗ hổng phổ biến nhất của backend, và viết test chứng minh đã chặn.

### Bản đồ
```mermaid
flowchart LR
    I["Dữ liệu không tin được"] --> J["Injection, XSS, CSRF"]
    W["Bạn là ai?"] --> O["OAuth2, OIDC, JWT"]
    O --> A["Bạn được làm gì? URL → chức năng → bản ghi"]
    S["Secret"] --> A
    T["Threat modeling: hỏi có hệ thống"] --> I & W & S
```
Hai câu hỏi đi suốt chủ đề: *dữ liệu này từ đâu tới, ai sửa được nó?* và *ai đã kiểm tra quyền, ở đâu?*

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| Trust boundary | ranh giới mà dữ liệu đi qua thì phải kiểm lại | "gọi nội bộ" không có nghĩa là tin được |
| AuthN, AuthZ | là ai, được làm gì | đăng nhập rồi chưa phải là có quyền |
| BOLA | đổi id là xem được của người khác | scope đúng vẫn dính |
| Defense in depth | nhiều lớp, mỗi lớp có thể hỏng | không phải cớ để làm lớp nào cũng sơ sài |
| Hash, mã hóa, ký | không đảo ngược; đảo được nếu có khóa; chứng minh nguồn | JWT được ký chứ **không** được giấu |

### Thứ tự học
1. [SEC-01](./01-owasp-top10-backend/README.md) → [SEC-04](./04-injection-xss-csrf/README.md): lỗ hổng cơ bản.
2. [SEC-02](./02-authn-authz-oauth2-oidc/README.md) → [SEC-03](./03-jwt-pitfalls/README.md) → [SEC-07](./07-spring-security-in-practice/README.md): danh tính và quyền, từ giao thức tới code.
3. [SEC-05](./05-secret-handling/README.md) → [SEC-06](./06-threat-modeling/README.md): secret, rồi cách nghĩ hệ thống.
4. [SEC-08](./08-audit-log-data-protection/README.md) khi hệ giữ tiền hoặc dữ liệu cá nhân.

### Tự thí nghiệm
- Chỉ thử tấn công trên lab của bạn hoặc ứng dụng luyện tập như [OWASP Juice Shop](https://owasp.org/www-project-juice-shop/).
- Với mỗi endpoint có `{id}`, viết test "người A gọi id của người B".

### Kiểm tra cả chủ đề
<details><summary>API kiểm tra chữ ký JWT đúng. Còn thiếu gì?</summary>

`exp`, `iss`, `aud`, thuật toán được phép; sau đó là quyền theo chức năng và **quyền trên từng bản ghi**. Chữ ký chỉ nói token do ai phát ra.
</details>
<details><summary>Lỡ commit một mật khẩu DB rồi xóa ở commit sau. Đủ chưa?</summary>

Chưa: nó còn trong lịch sử và các bản clone. **Đổi mật khẩu ngay** là việc đầu tiên, rồi xem log truy cập, sau đó mới tới dọn lịch sử và thêm công cụ quét trước khi commit.
</details>

**Bẫy khi học:** học tên lỗ hổng như từ vựng. Với mỗi loại hãy viết được cả code lỗi, cách khai thác trong lab, và bản sửa.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| SEC-01 | [OWASP Top 10 cho backend](01-owasp-top10-backend/README.md) | Năm 1 · Q4 | ✍️ |
| SEC-02 | [AuthN/AuthZ: OAuth2 & OIDC](02-authn-authz-oauth2-oidc/README.md) | Năm 1 · Q4 | ✍️ |
| SEC-03 | [JWT pitfalls](03-jwt-pitfalls/README.md) | Năm 1 · Q4 | ✍️ |
| SEC-04 | [Injection, XSS, CSRF](04-injection-xss-csrf/README.md) | Năm 1 · Q4 | ✍️ |
| SEC-05 | [Quản lý secret & cấu hình an toàn](05-secret-handling/README.md) | Năm 1 · Q4 | ✍️ |
| SEC-06 | [Threat modeling (STRIDE)](06-threat-modeling/README.md) | Năm 3 · Q1 | ✍️ |
| SEC-07 | [Spring Security thực hành: filter chain, resource server, phân quyền](07-spring-security-in-practice/README.md) | Năm 1 · Q4 | ✍️ |
| SEC-08 | [Audit log và bảo vệ dữ liệu cá nhân](08-audit-log-data-protection/README.md) | Năm 1 · Q4 | ✍️ |

**Tài liệu gốc của chủ đề:** OWASP Top 10 · OWASP Cheat Sheet Series · RFC 6749, OIDC Core · Threat Modeling (Shostack)

<!-- CURRICULUM:END -->
