# SEC-02 · Lab — Keycloak + resource server

> **Mục tiêu:** lấy token thật, bảo vệ API, kiểm tra sáu tình huống.
> **Thời lượng:** 2 giờ · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần Docker, khoảng 1 GB RAM.

## 1. Keycloak
```yaml
services:
  keycloak:
    image: quay.io/keycloak/keycloak:26.0
    command: start-dev
    environment: { KC_BOOTSTRAP_ADMIN_USERNAME: admin, KC_BOOTSTRAP_ADMIN_PASSWORD: admin }
    ports: ["127.0.0.1:8180:8080"]
```
Trong console `http://localhost:8180`:
1. Realm `shop`. Người dùng `an`, `binh`, đặt mật khẩu (tắt Temporary), điền đủ tên và email.
2. Client scope `orders.read`, `orders.write`; trong `orders.read` thêm mapper **Audience** = `shop-api`. Làm tương tự với `orders.write`.
3. Client `shop-web`: public, Standard flow, PKCE S256, redirect `http://localhost:3000/callback`. Gán hai scope dạng *Optional*.
4. Client `warehouse-job`: confidential, bật Service accounts, gán `orders.read` dạng *Default*.
5. Client `survey-app`: confidential, service accounts, **không** gán scope nào.

## 2. API
Spring Boot: `spring-boot-starter-web`, `spring-boot-starter-oauth2-resource-server`. Cấu hình như [README §4.1](../README.md) với `issuer-uri: http://localhost:8180/realms/shop`. Controller trả `jwt.getSubject()` và danh sách authority.

## 3. Sáu tình huống
```bash
KC=http://localhost:8180/realms/shop/protocol/openid-connect
TOKEN=$(curl -s $KC/token -d grant_type=client_credentials -d client_id=warehouse-job -d client_secret=… | jq -r .access_token)
echo "$TOKEN" | cut -d. -f2 | tr '_-' '/+' | base64 -d 2>/dev/null; echo      # payload, giải mã tại máy mình
curl -i -H "Authorization: Bearer $TOKEN" localhost:8080/api/orders/1
```

| # | Tình huống | Dự đoán | Kết quả | `WWW-Authenticate` |
| :---: | :--- | :---: | :---: | :--- |
| 1 | không token | | | |
| 2 | token `warehouse-job`, GET | | | |
| 3 | token `warehouse-job`, POST | | | |
| 4 | token `survey-app` | | | |
| 5 | sửa một ký tự ở phần chữ ký | | | |
| 6 | hết hạn (đặt lifespan 1 phút, chờ > 2 phút) | | | |

Sau đó **xóa dòng `audiences`** và chạy lại #4. Có vào được không? Vì sao vẫn 403 hoặc nay thành 200, tùy scope?

## 4. Luồng có người dùng
Tự dựng URL `/auth` với PKCE (E6), đăng nhập `an`, lấy `code` trên thanh địa chỉ, đổi bằng `curl`. So `access_token` với `id_token`: claim nào khác?

## 5. Dọn dẹp
`docker compose down -v`

## 6. Khi gặp lỗi
- `The iss claim is not valid`: token lấy qua host khác với `issuer-uri` (localhost và tên container).
- 401 với `aud`: thiếu Audience mapper.
- `Account is not fully set up`: người dùng thiếu email/tên hoặc mật khẩu tạm.
- Phím `base64 -d` báo lỗi: thiếu ký tự đệm `=`; phần lớn nội dung vẫn hiện.
