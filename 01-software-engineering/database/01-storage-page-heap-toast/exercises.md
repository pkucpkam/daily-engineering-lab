# DB-01 · Bài tập — Storage: page, heap tuple, TOAST

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm chắc 8KB page, Tuple Header, `UPDATE = INSERT`, `fillfactor` HOT & TOAST | 5 | 25' |
| 🟡 L2 — Apply | Chạy lab `pageinspect` thật trên PG 14.15, đo HOT ratio `ff=100` vs `70` & TOAST | 3 | 70' |
| 🔴 L3 — Deep | Ticket Production: Bảng ví phình 10GB vì thiếu HOT Update & `SELECT *` chậm vì TOAST | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Giải thích hiện tượng "Bắt chéo `t_ctid`" sau 2 lần `UPDATE` liên tiếp
Giả sử dòng `id = 1` ban đầu ở `ctid = (0, 1)`. Bạn chạy `UPDATE` lần 1 tạo phiên bản ở `(0, 2)`, rồi chạy tiếp `UPDATE` lần 2 tạo phiên bản ở `(0, 3)`. Hãy điền các giá trị **`t_xmin`**, **`t_xmax`** (`0` hay ID Tx), và **`t_ctid`** cho cả 3 tuple `(0, 1)`, `(0, 2)`, `(0, 3)` (giả sử Tx INSERT là 100, Tx UPDATE 1 là 101, Tx UPDATE 2 là 102).

---

### E2. Tại sao một bảng 10 triệu dòng chỉ lưu 1 cột `INT` (4 bytes) lại nặng tới ~320 MB chứ không phải 40 MB?
Tính chi phí tối thiểu tính bằng byte trên mỗi dòng (`HeapTuple`) bên trong trang 8KB của PostgreSQL (`Line Pointer`, `Tuple Header`, alignment padding).

---

### E3. Hai điều kiện để PostgreSQL thực hiện **HOT Update** — và điều gì phá vỡ nó?
Một bảng `user_balance (id PK, balance INT, updated_at TIMESTAMPTZ)` đặt `fillfactor = 70`. Dev viết `UPDATE user_balance SET balance = balance + 100, updated_at = NOW() WHERE id = 1`.
1. Ban đầu chỉ có PK ở `id`: lệnh UPDATE này có đạt HOT Update không?
2. Sau đó Ops thêm `CREATE INDEX idx_updated_at ON user_balance (updated_at)`: chuyện gì xảy ra với tỷ lệ HOT Update và hiệu năng ghi của bảng?

---

### E4. Vì sao `ROLLBACK` một lệnh `UPDATE 1 triệu dòng` trong PostgreSQL lại xong trong vài millisecond, còn `ROLLBACK` trên MySQL InnoDB lại có thể treo cả phút?
So sánh kiến trúc ghi phiên bản mới trực tiếp ra Heap của PostgreSQL so với kiến trúc Undo Log ghi đè in-place của MySQL InnoDB / Oracle.

---

### E5. Khi nào TOAST kích hoạt và chiến lược `EXTENDED` vs `EXTERNAL` khác nhau điểm nào?
Giả sử cột `raw_video_log TEXT` dài `50 KB` thường xuyên bị truy vấn hàm cắt chuỗi `SUBSTRING(raw_video_log FROM 40000 FOR 100)`. Chiến lược `STORAGE` nào (`EXTENDED` vs `EXTERNAL`) hợp hơn cho cột đó?

---

## 🟡 L2 — Apply

### E6. Soi trang 8KB trước/sau `UPDATE` bằng `pageinspect` trên PostgreSQL thật
<details><summary>💡 Hint (mở nếu cần)</summary>

Chạy `mvn -o -B verify exec:java` trong `./lab/` và đọc kết quả `[1a]` và `[1b]` của `StorageLabRunner.java`. Để ý bit cờ `tInfomask2 = 16387` (`16384 | 3`) ở dòng cũ và `32771` (`32768 | 3`) ở dòng mới!

</details>

1. Chạy `mvn -o -B verify exec:java` trong `./lab/`.
2. Đối chiếu kết quả `[1a]` và `[1b]`: chứng minh vì sao `lp=1` sau `UPDATE` vẫn giữ nguyên `lpLen=40` và `tXmin=735`, đồng thời biến `tXmax` đổi từ `0` $\to$ `736` và `tCtid` nhảy từ `(0,1)` $\to$ `(0,2)`.
3. Giải thích con số `16387` (`0x4003`) ở `lp=1` và `32771` (`0x8003`) ở `lp=2` trong output thật của PG 14.15!

---

### E7. Thực nghiệm chứng minh `fillfactor = 70` cứu HOT Update & Kiểm tra TOAST
<details><summary>💡 Hint (mở nếu cần)</summary>

Xem kết quả `[2]` và `[3]` trong `StorageLabRunner.java`. Để ý tổng dung lượng trang chính `mainHeapBytes = 8,192` so với `toastBytes = 81,920` khi lưu 1 dòng `38,400` ký tự.

</details>

1. Ghi lại tỷ lệ `HOT` vs `non-HOT` ở `fillfactor = 100` (`0 / 125`) và `fillfactor = 70` (`125 / 125`) khi cập nhật 25% số dòng mỗi trang.
2. Trả lời: Nếu một job ban đêm chạy **`UPDATE ff_70 SET counter = 0` lên 100% số dòng cùng 1 lúc** (không chạy `VACUUM` ở giữa), tại sao tỷ lệ HOT Update không thể đạt 100% mà chỉ đạt tầm `~45%` (`225 / 500`)?

---

### E8. Thực hành `page_header()` xem lượng `Free Space` còn lại trên trang 8KB
<details><summary>💡 Hint (mở nếu cần)</summary>

Xem [PgStorageInspector.java](./lab/solutions/PgStorageInspector.java) và [inspect-storage.sql](./lab/scripts/inspect-storage.sql). Công thức tính khoảng trống tự do trên trang 8KB là `upper - lower`.

</details>

Chạy `java .\solutions\PgStorageInspector.java` (hoặc khởi động `docker compose up -d` trong `./lab/` để dùng `psql` tương tác) và giải thích: mỗi khi bạn `INSERT` thêm 1 dòng mới dài 40 bytes (cộng 4 bytes `Line Pointer`), con số `pd_lower` và `pd_upper` dịch chuyển theo hướng nào?

---

## 🔴 L3 — Deep

### E9. Ticket Production: Bảng ví điện tử nặng 18 GB dù chỉ có 2 triệu user & API liệt kê đơn hàng ăn 400 ms I/O
Bạn nhận 2 báo cáo hiệu năng trên cùng một cụm **PostgreSQL 14**:

**Sự cố 1 (Bảng `wallet_accounts` — 2 triệu dòng, 18 GB trên đĩa, tốc độ ghi chậm dần):**
- Cấu trúc: `id BIGINT PK, user_id BIGINT UNIQUE, balance BIGINT, last_tx_at TIMESTAMPTZ`.
- Có thêm index `idx_wallet_last_tx ON wallet_accounts (last_tx_at)`.
- Mỗi giây hệ thống chạy ~3,000 câu: `UPDATE wallet_accounts SET balance = balance + ?, last_tx_at = NOW() WHERE id = ?`.
- Truy vấn thống kê `pg_stat_user_tables` báo: `n_tup_upd = 480,000,000`, **`n_tup_hot_upd = 12,000` (~0.002%)**! Cả 3 index (`PK`, `user_id`, `idx_wallet_last_tx`) phình nặng gấp 4 lần kích thước thực tế!

**Sự cố 2 (API `GET /api/v1/orders?page=1&size=50` tốn 420 ms mỗi lần gọi):**
- Code Java 7/Hibernate dùng `findTop50ByMerchantIdOrderByCreatedAtDesc` map lên Entity `OrderEntity` (chứa cột `rawWebhookPayload TEXT` kích thước trung bình `45 KB`, UI hoàn toàn không dùng đến cột này ở màn hình danh sách!).

**Yêu cầu:**
1. Chẩn đoán **2 nguyên nhân kép** giết chết **HOT Update** ở Sự cố 1 (`idx_wallet_last_tx` + `fillfactor`), và đưa ra phương án tái cấu trúc SQL/Index/Schema để đưa `n_tup_hot_upd` từ **`0.002%` lên `> 85%`** mà vẫn phục vụ được nếu có báo cáo theo `last_tx_at` theo ngày!
2. Giải thích **cơ chế lưu trữ bên dưới PostgreSQL** gây ra độ trễ `420 ms` ở Sự cố 2 (`pg_toast`), và viết cách sửa sạch ở cả tầng SQL/DTO Projection lẫn Java/JPA Entity!

<details><summary>💡 Hint</summary>

- **Sự cố 1:** `idx_wallet_last_tx` khóa cứng HOT Update vì `last_tx_at = NOW()` thay đổi ở mỗi transaction! Muốn HOT Update trên bảng ví: bỏ `idx_wallet_last_tx` khỏi `wallet_accounts` (đẩy lịch sử thời gian giao dịch sang bảng append-only `wallet_ledger` hoặc chấp nhận không index `last_tx_at`), **VÀ** hạ `fillfactor = 75` + tune `autovacuum` chặt hơn (`autovacuum_vacuum_scale_factor = 0.02`) để dọn page liên tục!
- **Sự cố 2:** `45 KB` nằm ngoài bảng chính trong **`pg_toast`**. Dùng `SELECT *` của JPA Entity bắt buộc PostgreSQL nhảy thêm hàng chục lượt lookup + giải nén `pglz` từ `pg_toast` cho cả 50 dòng! Sửa bằng **DTO / Interface Projection** chỉ `SELECT id, merchant_id, status, total, created_at` (hoặc tách cột blob ra bảng `order_payloads` 1-1 lazy!).

</details>
