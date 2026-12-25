# CICD-10 · Đáp án — Migration an toàn

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Sống; ms. (b) Mã cũ *không* sống nếu còn đọc; ms. (c) Sống; ms: `now()` là *stable*, được tính một lần, không viết lại bảng. (d) Rủi ro; viết lại, rất lâu. (e) Sống nhưng chặn ghi vài phút. (f) Mã cũ có thể lỗi khi ghi dữ liệu mồ côi; quét kiểm tra trong khi chặn ghi trên hai bảng → dùng `NOT VALID` + `VALIDATE`.
</details>

### E2
<details><summary>Xem đáp án</summary>

Thêm `id_new bigint` → trigger đồng bộ → backfill → unique index `CONCURRENTLY` → `NOT NULL` qua CHECK → trong một transaction ngắn: đổi tên cột, chuyển PK sang index đã có, chuyển sequence → xử lý các bảng có FK trỏ tới (thường là phần khó nhất) → xóa cột cũ.
</details>

### E3
<details><summary>Xem đáp án</summary>

DDL chờ báo cáo; mọi truy vấn mới chờ DDL. Hủy **205** trước (`pg_cancel_backend`): cả hàng đợi thoát ngay, không mất gì vì DDL chưa làm gì. Hủy 101 cũng gỡ được nhưng làm hỏng báo cáo của người khác.
</details>

### E4
<details><summary>Xem đáp án</summary>

Undo của `ADD COLUMN` là `DROP COLUMN`: mất dữ liệu ghi từ lúc đó. Undo của `DROP` thì không thể. Và undo lại là một DDL nữa, chạy đúng lúc đang sự cố. An toàn đến từ việc *mã cũ chạy được với schema mới*.
</details>

### E5
<details><summary>Xem đáp án</summary>

Không có `lock_timeout`: truy vấn khác chờ gần bằng phần còn lại của truy vấn dài. Có: tối đa ~2 giây, DDL báo `canceling statement due to lock timeout`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Lỗi xuất hiện ở bước 5–6 thường do tiến trình v3 chưa tắt hẳn. Nếu có lỗi "cached plan must not change result type": `SELECT *` với prepared statement sau khi đổi schema; tránh `SELECT *`.
</details>

### E7
<details><summary>Xem đáp án</summary>

Thẳng: giữ khóa suốt lúc quét. Ba bước: `ADD CHECK NOT VALID` (ms) → `VALIDATE` (quét, không chặn) → `SET NOT NULL` (ms vì đã có CHECK hợp lệ) → xóa CHECK.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Bởi pod **v1**, trong 10:02–10:31, ở những dòng backfill *đã đi qua* hoặc dòng mới tạo sau vị trí của nó.
2. Trống: đơn mới do v1 tạo sau khi backfill xong, chỉ có `total`. Cũ: đơn đã backfill rồi bị v1 sửa `total`.
3. `UPDATE orders SET total_amount = total WHERE total_amount IS DISTINCT FROM total;`, *chỉ khi* mọi nơi ghi đều ghi `total` đúng: v2 và v3 ghi cả hai nên `total` vẫn là nguồn đúng. Nếu đã có bản chỉ ghi `total_amount` (v4), câu này sẽ **ghi đè dữ liệu mới bằng dữ liệu cũ**. Xác nhận không có v4 trước.
4. `SELECT count(*) … IS DISTINCT FROM` = 0 ngay trước v3. Và thứ tự đúng: backfill *sau* khi rolling v2 xong hẳn.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Mã đang chạy còn dùng tên cũ.
2. Sáu bước ở §3.3; pod cũ chưa ghi cột mới nên đọc mới sẽ thiếu.
3. Truy vấn dài giữ khóa → DDL chờ → mọi truy vấn sau chờ DDL.
4. CHECK NOT VALID → VALIDATE → SET NOT NULL.
5. Transaction dài, khóa lâu, không chạy tiếp được từ giữa, chặn deploy.
</details>
