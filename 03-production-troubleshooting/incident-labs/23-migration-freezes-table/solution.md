# INC-23 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
Hai điều vô hại riêng lẻ gặp nhau:
1. 13:20, một người mở công cụ BI, chạy `SELECT` trên `orders` rồi đi họp. Công cụ tắt autocommit nên transaction **vẫn mở** và giữ khóa `ACCESS SHARE`.
2. 14:02, `ALTER TABLE orders ADD COLUMN` cần `ACCESS EXCLUSIVE`, xung đột với *mọi* khóa, nên chờ phiên trên.

Từ đó mọi `SELECT` trên `orders` xếp sau `ALTER`.

```mermaid
flowchart RL
    A["4102 · bi_user<br/>idle in transaction từ 13:20<br/>giữ ACCESS SHARE"]
    B["5230 · migrator<br/>ALTER TABLE<br/>chờ ACCESS EXCLUSIVE"] --> A
    C["118 phiên order_api<br/>SELECT / INSERT"] --> B
```

Kết quả lab, cùng hình dạng:
```text
pid=84052 blocked_by={}      state=idle in transaction  SELECT count(*) FROM orders
pid=81536 blocked_by={84052} state=active               ALTER TABLE orders ADD COLUMN channel text
pid=82388 blocked_by={81536} state=active               SELECT count(*) FROM orders
```

## 2. Vì sao `SELECT` phải chờ, dù không xung đột với phiên BI?
`ACCESS SHARE` (của SELECT) hợp với `ACCESS SHARE` (của BI). Nhưng PostgreSQL xếp hàng công bằng: người mới xung đột với một yêu cầu *đang chờ* thì xếp sau nó. Nếu không, trên bảng có hàng nghìn `SELECT` mỗi giây, `ALTER` sẽ không bao giờ tới lượt. Cái giá là một `ALTER` đang chờ chặn được cả bảng.

Khóa được nhả khi **transaction** kết thúc, không phải khi câu lệnh chạy xong.

## 3. Vì sao 2 ms ở staging?
Staging không có ai mở transaction 42 phút. Con số 2 ms đo *thời gian làm việc*, không đo *thời gian chờ khóa*. Thử migration trên staging không chứng minh được gì về phần chờ, trừ khi có tải và có transaction dài chạy cùng.

## 4. Vì sao rollback không giúp?
Migration chạy trong bước riêng, bằng một connection riêng. Quay lại v8.3 không hủy câu `ALTER` đang chờ. Pod mới của v8.3 cũng cần `SELECT` trên `orders`, và cũng xếp hàng.

Trang sản phẩm: dùng chung connection pool với trang đơn hàng. 30 connection đều đứng chờ `orders` thì không còn cái nào cho sản phẩm ([INC-02](../02-db-pool-exhaustion/README.md)).

14:21 tự hết: người dùng BI quay lại, đóng công cụ. Transaction kết thúc, `ALTER` chạy 2 ms, hàng đợi trôi hết.

## 5. Một lệnh lúc 14:06
```sql
SELECT pg_cancel_backend(5230);   -- hủy câu ALTER đang chờ
```
Hàng đợi tan ngay: 118 phiên chỉ xung đột với `ALTER`, không xung đột với BI. Không mất gì, vì `ALTER` chưa làm gì cả.

- Diệt phiên BI (`pg_terminate_backend(4102)`) cũng được: `ALTER` chạy xong trong 2 ms. Nhưng bạn cắt việc của một người mà chưa biết họ đang làm gì, và nếu còn phiên dài thứ hai thì chưa hết.
- `pg_cancel_backend(4102)` **không có tác dụng**: phiên đó không chạy câu lệnh nào để hủy.
- Diệt 118 phiên ứng dụng: chúng quay lại xếp hàng ngay.
- Khởi động lại DB: có hết, nhưng cắt mọi thứ và mất cache.

## 6. Sửa
**Migration:** `SET lock_timeout = '2s'` rồi thử lại vài lần, cách nhau tăng dần. Lab, test thứ hai: `ALTER` bỏ cuộc sau 500 ms, `SELECT` chạy được ngay, và thử lại thành công khi phiên kia đã đóng. Người dùng chỉ khựng tối đa đúng bằng `lock_timeout`.

**Phiên bị bỏ quên:**
```sql
ALTER ROLE bi_user SET idle_in_transaction_session_timeout = '60s';
ALTER ROLE bi_user SET statement_timeout = '10min';
```
Cho BI chạy trên replica. Đặt cả cho user ứng dụng, với giá trị phù hợp.

## 7. Phòng ngừa
- Pipeline từ chối file migration có DDL mà không có `lock_timeout`. Có công cụ sẵn: Squawk.
- Trước khi migrate: dừng nếu có transaction cũ hơn 1 phút (`pg_stat_activity.xact_start`).
- Cảnh báo: transaction mở lâu nhất > 5 phút, và số phiên chờ khóa > 10.
- Mỗi nhóm chức năng một connection pool, để một bảng kẹt không kéo cả ứng dụng.
- Transaction bỏ quên còn gây hại khi không có migration nào: nó chặn VACUUM ([DB-09](../../../01-software-engineering/database/09-vacuum-bloat/README.md)).

## 8. Kiến thức liên quan
[CICD-10 · Migration an toàn](../../../02-devops-and-cloud/ci-cd-pipelines/10-db-migration-expand-contract/README.md) · [DB-12 · Khóa](../../../01-software-engineering/database/12-row-locks-skip-locked/README.md) · [DB-15 · Chuỗi timeout](../../../01-software-engineering/database/15-timeout-chain/README.md)
</details>
