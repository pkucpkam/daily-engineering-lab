# SEC-07 · Lab — API đơn hàng, mỗi cạm bẫy một test

> **Mục tiêu:** thấy chain thật, 401/403 thật với JWT ký thật, và ba lỗ hổng: BOLA, self-invocation, handler nuốt 403.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ✅ Đã chạy ngày 28/12/2026: 12/12 test xanh (JDK 21, Spring Boot 3.5.4, Windows 11).

## 0. Yêu cầu môi trường
JDK 21, Maven 3.9+. Không cần Docker: `KeyConfig` sinh cặp khóa RSA trong bộ nhớ thay cho authorization server. Bản dùng Keycloak nằm ở [lab SEC-02](../../02-authn-authz-oauth2-oidc/lab/README.md).

## 1. Cấu trúc
```text
lab/
├── src/main/java/lab/security/spring/
│   ├── SecurityConfig.java      # 2 chain, converter đọc claim roles
│   ├── KeyConfig.java           # decoder (iss, exp, aud) + encoder cho test
│   ├── OrderPolicy.java         # luật theo bản ghi
│   ├── OrderService.java        # có 2 method SAI có chủ đích
│   ├── OrderController.java
│   └── CatchAllAdvice.java      # SAI có chủ đích, bật bằng lab.catch-all=true
├── src/test/java/…              # AuthenticationTest (6), AuthorizationTest (4), CatchAllAdviceTest (1)
└── solutions/                   # E7
```
Dữ liệu: đơn 1 của An (HN, 2 triệu), đơn 2 của Bình (HN, 80 triệu), đơn 3 của Bình (HCM, 1 triệu).

## 2. Chạy
```bash
mvn -B verify
mvn -B test -Dtest=AuthenticationTest
```

## 3. Các bước thí nghiệm

### Bước 1 — Nhìn chain
Chạy `AuthenticationTest`, đọc phần `CHAIN` trong output. **Dự đoán trước:** chain công khai có `BearerTokenAuthenticationFilter` không? Chain nào có `CsrfFilter`?

### Bước 2 — Ma trận quyền
Trước khi đọc `AuthorizationTest`, tự điền bảng: An, Lan (quản lý HN), quản lý HN tên An × đọc đơn 1, 2, 3 và duyệt đơn 1, 2.

### Bước 3 — Phá
Làm E5: bỏ từng lớp bảo vệ và xem test nào đỏ.

## 4. Kết quả tham khảo

| Tình huống | Mã |
| :--- | :---: |
| Không token | 401 |
| Sai `aud` hoặc `iss`, chữ ký đúng | 401 |
| Hết hạn 30 giây / 120 giây | 200 / 401 |
| Thiếu scope | 403 |
| An đọc đơn của Bình, bản lỗi / bản đúng | **200** / 404 |
| Quản lý duyệt đơn vượt hạn mức, hoặc đơn của mình | 403 |
| Endpoint quên khai báo | 403 |
| Bị chặn ở service khi có handler bắt mọi exception | **500** |

Số filter: chain công khai 11, chain API 13. Con số này đổi theo phiên bản Spring Security.

## 5. Giải thích kết quả
Chain: README §3.1–§3.2. JWT: §3.3. BOLA: §3.4. Self-invocation: §3.5. Mã 500: §3.8.

## 6. Biến thể để tự khám phá
- Đổi `@Order` của hai chain cho nhau và khởi động lại. Bản trong lab dừng với `UnreachableFilterChainException`; đọc thông báo và giải thích.
- Thêm claim `realm_access.roles` kiểu Keycloak và sửa converter.

## 7. Dọn dẹp
Không cần.
