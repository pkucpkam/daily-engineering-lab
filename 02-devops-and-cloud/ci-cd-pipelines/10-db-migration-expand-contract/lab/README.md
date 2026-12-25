# CICD-10 · Lab — Hàng đợi khóa và đổi tên cột không lỗi

> **Mục tiêu:** tự làm bảng đứng hình, rồi đổi tên cột dưới tải với 0 lỗi.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**

## 0. Chuẩn bị
```bash
docker run -d --name pg-mig -e POSTGRES_PASSWORD=lab -p 5432:5432 postgres:17
docker exec -i pg-mig psql -U postgres <<'SQL'
CREATE TABLE orders(id bigserial PRIMARY KEY, customer_id int NOT NULL, total numeric(14,2) NOT NULL, note text);
INSERT INTO orders(customer_id, total, note)
SELECT (random()*100000)::int, (random()*1000)::numeric(14,2), repeat('x', 80) FROM generate_series(1, 5000000);
VACUUM ANALYZE orders;
SQL
```

## Phần A — Hàng đợi khóa
Ba terminal, mỗi cái `docker exec -it pg-mig psql -U postgres`, bật `\timing on`.
```sql
-- T1
BEGIN; SELECT count(*) FROM orders; SELECT pg_sleep(30); COMMIT;
-- T2 (trong lúc T1 ngủ)
ALTER TABLE orders ADD COLUMN x1 int;
-- T3 (ngay sau T2)
SELECT total FROM orders WHERE id = 1;
```
**Dự đoán** T3 mất bao lâu? Lặp lại với `SET lock_timeout = '2s';` ở T2.

| | T2 | T3 |
| :--- | ---: | ---: |
| Không `lock_timeout` | | |
| Có | | |

Trong lúc chờ, mở terminal thứ tư, chạy truy vấn ở [README §5](../README.md). Đọc cột `blocked_by`.

Đo từng DDL: `ADD COLUMN d1 int DEFAULT 0`; `ADD COLUMN d2 uuid DEFAULT gen_random_uuid()`; `ALTER COLUMN customer_id TYPE bigint`. Cái nào viết lại bảng? So `SELECT pg_relation_filenode('orders')` trước và sau.

## Phần B — Đổi tên `total` → `total_amount`
Một chương trình JDBC nhỏ (`org.postgresql:postgresql`) đóng vai các pod. Viết bốn chế độ:

| Chế độ | Ghi | Đọc |
| :--- | :--- | :--- |
| v1 | total | total |
| v2 | cả hai | total |
| v3 | cả hai | total_amount |
| v4 | total_amount | total_amount |

Mỗi "pod" là một thread lặp: chèn một đơn, sửa một đơn ngẫu nhiên, đọc lại, *so với giá trị vừa ghi*; đếm lỗi SQL và số lần đọc sai. Chạy 3 pod; "rolling" bằng cách đổi chế độ từng pod cách nhau 5 giây.

1. **Cách sai trước:** ba pod v1 đang chạy, `ALTER TABLE orders RENAME COLUMN …`. Đếm lỗi trong 15 giây. Đổi tên lại.
2. **Cách đúng:** theo bảng [README §3.3](../README.md). Backfill bằng mã §4.3. Trước khi lên v3:
```sql
SELECT count(*) FROM orders WHERE total_amount IS DISTINCT FROM total;
```
3. **Tái hiện E8:** backfill *trước khi* pod cuối lên v2.

| Lần | Lỗi SQL | Đọc sai | Dòng lệch trước v3 |
| :--- | ---: | ---: | ---: |
| RENAME thẳng | | | — |
| Đúng thứ tự | | | |
| Backfill sớm | | | |

Trước v4 nhớ `ALTER TABLE orders ALTER COLUMN total DROP NOT NULL`, nếu không mọi lệnh chèn của v4 đều lỗi.

## Kỳ vọng
T3 chờ gần bằng thời gian còn lại của T1. Đúng thứ tự: 0 lỗi, 0 đọc sai.

## 🧹 Dọn
`docker rm -f pg-mig`

## Khi gặp lỗi
- Cổng 5432 bận: đổi `-p 5433:5432`.
- Chèn 5 triệu dòng lâu: giảm còn 1 triệu; hàng đợi khóa vẫn thấy rõ.
