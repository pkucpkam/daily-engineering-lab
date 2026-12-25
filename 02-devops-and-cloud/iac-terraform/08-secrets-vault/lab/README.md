# IAC-08 · Lab — Vault cấp mật khẩu PostgreSQL một giờ

> **Mục tiêu:** thấy một user DB sinh ra và chết đi; hiểu lease.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí:** **$0**, chạy hoàn toàn bằng Docker.

## 1. Khởi động
`docker-compose.yml`:
```yaml
services:
  postgres:
    image: postgres:17
    environment: { POSTGRES_PASSWORD: root-lab, POSTGRES_DB: orders }
    ports: ["5432:5432"]
  vault:
    image: hashicorp/vault:1.18
    command: server -dev -dev-root-token-id=root -dev-listen-address=0.0.0.0:8200
    environment: { VAULT_ADDR: "http://127.0.0.1:8200", VAULT_TOKEN: root }
    cap_add: [IPC_LOCK]
    ports: ["8200:8200"]
```
Chế độ `-dev`: tự unseal, dữ liệu trong RAM, token là `root`. **Chỉ dùng để học.**
```bash
docker compose up -d
docker compose exec -T postgres psql -U postgres orders <<'SQL'
CREATE TABLE orders(id bigserial PRIMARY KEY, note text);
CREATE ROLE orders_app NOLOGIN;
GRANT SELECT, INSERT ON orders TO orders_app;
GRANT USAGE ON SEQUENCE orders_id_seq TO orders_app;
CREATE ROLE vault_admin LOGIN PASSWORD 'temp' CREATEROLE;
GRANT orders_app TO vault_admin WITH ADMIN OPTION;
GRANT pg_signal_backend TO vault_admin;
SQL
```

## 2. Cấu hình Vault
```bash
docker compose exec vault sh
vault secrets enable database
vault write database/config/orders plugin_name=postgresql-database-plugin allowed_roles=orders-app \
  connection_url='postgresql://{{username}}:{{password}}@postgres:5432/orders?sslmode=disable' \
  username=vault_admin password=temp
vault write -force database/rotate-root/orders
vault write database/roles/orders-app db_name=orders default_ttl=2m max_ttl=10m \
  creation_statements="CREATE ROLE \"{{name}}\" LOGIN PASSWORD '{{password}}' VALID UNTIL '{{expiration}}' IN ROLE orders_app;"
```
Sau `rotate-root`, thử `psql` bằng `vault_admin/temp`: kết quả?

## 3. Xin credential
```bash
vault read database/creds/orders-app
```
**Dự đoán:** chạy lệnh trên ba lần thì `pg_roles` có mấy user mới? Sau 2 phút còn mấy?
```bash
docker compose exec postgres psql -U postgres -c "SELECT rolname, rolvaliduntil FROM pg_roles WHERE rolname LIKE 'v-%'"
```
| Thời điểm | Số user | Ghi chú |
| :--- | ---: | :--- |
| ngay sau 3 lần đọc | | |
| sau 2 phút | | |

## 4. Gia hạn và thu hồi
Xin một cặp mới, ghi `lease_id`. `vault lease renew <lease_id>` vài lần; tới `max_ttl` thì sao?
Mở `psql` bằng user động (đăng nhập qua `localhost` từ máy bạn), để đó. `vault lease revoke <lease_id>`. Chạy `SELECT 1;` rồi `SELECT * FROM orders;` trong phiên cũ. Mở phiên mới. Ghi ba kết quả.

## 5. Quyền tối thiểu
```bash
vault policy write orders-app - <<'EOF'
path "database/creds/orders-app" { capabilities = ["read"] }
EOF
vault token create -policy=orders-app -ttl=1h
```
Đăng nhập bằng token đó: đọc được `database/config/orders` không?

## 6. State có gì? (nối với Terraform)
Trong một thư mục trống, tạo `random_password` dạng `resource`, `apply`, rồi `terraform state pull | grep result`. Đổi sang khối `ephemeral` (cần `hashicorp/random` ≥ 3.7), làm lại.

## Kỳ vọng
User tự biến mất trong vòng vài giây tới vài chục giây sau khi lease hết.

## 🧹 Teardown
`docker compose down -v`

## Khi gặp lỗi
- `permission denied to create role` hoặc `must have admin option`: PostgreSQL 16+ siết quyền `CREATEROLE`; kiểm tra dòng `WITH ADMIN OPTION`.
- `role cannot be dropped because some objects depend on it`: user động đã sở hữu đối tượng hoặc được cấp quyền trực tiếp.
- `connection refused` trong Vault: dùng tên service `postgres`, không phải `localhost`.
