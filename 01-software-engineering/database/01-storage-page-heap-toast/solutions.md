# DB-01 · Đáp án — Storage: page, heap tuple, TOAST

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án (Chuỗi 3 phiên bản nối đuôi bằng `t_ctid`):**
- **`(0, 1)` (bản gốc):** `t_xmin = 100`, **`t_xmax = 101`** (bị thay thế bởi Tx 101), **`t_ctid = (0, 2)`**.
- **`(0, 2)` (sau UPDATE 1):** `t_xmin = 101`, **`t_xmax = 102`** (bị thay thế bởi Tx 102), **`t_ctid = (0, 3)`**.
- **`(0, 3)` (sau UPDATE 2 — bản sống mới nhất):** `t_xmin = 102`, **`t_xmax = 0`** (chưa ai xóa/sửa!), **`t_ctid = (0, 3)`** (tự trỏ chính mình!).
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
Trên kiến trúc 64-bit, chi phí lưu trữ tối thiểu cho **1 dòng chỉ có 1 cột `INT` (`4 bytes`)** gồm:
1. **`Line Pointer (ItemIdData)`:** `4 bytes` ở phần đầu trang.
2. **`HeapTupleHeaderData`:** `23 bytes` + `1 byte` bitmap/alignment = **`24 bytes`**.
3. **Dữ liệu cột `INT`:** **`4 bytes`**.
- **Tổng = `4 + 24 + 4 = 32 bytes/dòng`**! Với 10 triệu dòng: `10,000,000 * 32 ≈ 320 MB` (chưa tính trang có phần header `24 bytes` và padding cuối trang)! Đó là lý do `HeapTupleHeader` 24-byte chiếm phần lớn dung lượng với các bảng có ít cột nhỏ.
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Khi chỉ có PK ở `id`:** **CÓ** đạt HOT Update miễn là trang 8KB chứa dòng `id = 1` vẫn còn đủ chỗ trống cho 1 bản copy mới (rất dễ đạt nhờ `fillfactor = 70` chừa `30%` khoảng trống!).
2. **Khi thêm `idx_updated_at` trên cột `updated_at`:** Vì `updated_at = NOW()` **thay đổi giá trị ở MỌI lệnh `UPDATE`**, PostgreSQL **KHÔNG BAO GIỜ thực hiện được HOT Update nữa (0%)**! Cứ mỗi lần cập nhật `balance`, PostgreSQL buộc phải ghi thêm entry mới vào **CẢ `PK(id)` lẫn `idx_updated_at`**, làm chậm tốc độ ghi nặng nề và gây phình rác (*Index Bloat*) trên mọi index!
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **MySQL InnoDB:** Lưu dòng tại chỗ (*in-place*) trên trang B-Tree và sao lưu ảnh cũ vào **Undo Log**. Khi `ROLLBACK` 1 triệu dòng, InnoDB bắt buộc phải **đọc ngược Undo Log và ghi hoàn trả lại dữ liệu trên từng trang** (`undo rollback` có thể kéo dài hàng chục giây hoặc cả phút sau khi restart crash!).
- **PostgreSQL:** `UPDATE` vốn giữ nguyên bản cũ trong Heap (`t_xmax = current_tx`) và viết bản mới có `t_xmin = current_tx`. Khi `ROLLBACK`, PostgreSQL **chỉ việc đánh dấu Transaction ID đó trạng thái `ABORTED` trong bộ nhớ trạng thái `pg_xact` (`CLOG`) — xong trong vài millisecond (`O(1)`)!** Các giao dịch khác đọc trúng `t_xmin`/`t_xmax` của Tx aborted sẽ tự động bỏ qua bản nháp mới và đọc lại bản cũ nguyên vẹn (rác để `VACUUM` dọn sau).
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **Khi nào TOAST kích hoạt:** Khi tổng kích thước bản ghi vượt ngưỡng **`~2 KB`** (`TOAST_TUPLE_THRESHOLD`, ~1/4 trang 8KB).
- **Chọn chiến lược cho truy vấn `SUBSTRING(raw_video_log FROM 40000 FOR 100)`:** Nên đặt cột sang **`ALTER TABLE ... ALTER COLUMN raw_video_log SET STORAGE EXTERNAL;`**!
  - Với **`EXTENDED`** (mặc định, có nén `pglz`/`lz4`), muốn cắt 100 byte ở vị trí thứ `40,000`, PostgreSQL phải **giải nén cả khối TOAST từ byte 0 trở đi** rất tốn CPU.
  - Với **`EXTERNAL`** (không nén trên bảng TOAST), PostgreSQL **nhảy thẳng tới đúng chunk TOAST thứ 20 (~offset 40,000)** mà không cần giải nén từ đầu, tiết kiệm CPU cực lớn (chỉ đổi lại tốn thêm dung lượng đĩa)!
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Trong output thật của PG 14.15:
   - `[1a]` trước `UPDATE`: `lp=1` có `tXmin=735, tXmax=0, tCtid=(0,1)`.
   - `[1b]` sau `UPDATE`: `lp=1` vẫn giữ `tXmin=735`, nhưng `tXmax` nhảy thành **`736`** (ID giao dịch `UPDATE`) và `tCtid` trỏ tiếp sang **`(0,2)`**; đồng thời xuất hiện `lp=2` có `tXmin=736, tXmax=0, tCtid=(0,2)`.
2. Giải mã bit cờ `tInfomask2`:
   - `16387 = 16384 + 3 = 0x4000 (HEAP_HOT_UPDATED) | 3 attributes` $\implies$ đánh dấu `lp=1` đã được cập nhật theo chuỗi **HOT** sang dòng khác ngay trên trang 0!
   - `32771 = 32768 + 3 = 0x8000 (HEAP_ONLY_TUPLE) | 3 attributes` $\implies$ đánh dấu `lp=2` là phiên bản **Heap-Only** nằm trong chuỗi HOT, **không hề có con trỏ trực tiếp từ Index**!
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Kết quả đo thật `[2]`:
   - `fillfactor = 100`: **`HOT = 0`** | `non-HOT = 125`
   - `fillfactor = 70`: **`HOT = 125`** | `non-HOT = 0` (**100% HOT Update**).
2. **Vì sao cập nhật 100% số dòng cùng lúc trên bảng `fillfactor = 70` chỉ đạt khoảng `~45%` (`225/500`) HOT?**
   - Với `fillfactor = 70`, mỗi trang 8KB đã chứa **`70%` dữ liệu sống** và chỉ chừa lại **`30%` chỗ trống**.
   - Một lệnh `UPDATE` toàn bảng (không `WHERE`) trong **1 transaction duy nhất** cố gắng sao chép cả `70%` dữ liệu mới vào phần trống chỉ rộng **`30%`** (và chưa thể prune bản cũ vì transaction vẫn đang chạy!) $\implies$ tối đa chỉ nhét vừa khoảng `30 / 70 ≈ 43%–45%` (`225/500` dòng đo được!) vừa trang cũ trước khi tràn sang trang mới! Để `100%` cập nhật hàng loạt vẫn HOT, phải hạ `fillfactor <= 48` (hoặc chia batch update + `VACUUM` xen kẽ).
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Đáp án:**
Xem mẫu `PgStorageInspector.java` và `scripts/inspect-storage.sql`:
- `pd_lower` (ban đầu = `24` bytes) sẽ **tăng lên `+4 bytes`** mỗi khi thêm 1 `Line Pointer` mới từ trên xuống.
- `pd_upper` (ban đầu = `8,192` bytes) sẽ **giảm đi `>= 40 bytes` (làm tròn căn lề `MAXALIGN = 8` bytes)** mỗi khi chèn thêm 1 `Heap Tuple` từ đáy trang lên.
- Khoảng trống còn lại trong trang là **`upper - lower`**; ngay khi `upper - lower < (tupleSize + 4)`, trang được đánh dấu đầy (`fillfactor` đạt ngưỡng sớm hơn nếu nhỏ hơn 100!).
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án:**

**1. Sự cố 1 (`wallet_accounts` mất HOT Update, phình 18 GB):**
- **Hai nguyên nhân gốc:**
  1. **`idx_wallet_last_tx` trên cột `last_tx_at`:** Vì câu `UPDATE` luôn gán `last_tx_at = NOW()` (giá trị mới liên tục trên cột đã đánh index!), điều kiện *"không đổi cột index"* bị phá vỡ ở **99.998% giao dịch**, làm mỗi `UPDATE` phải ghi mới vào cả 3 B-Tree index (`PK`, `user_id`, `idx_wallet_last_tx`).
  2. **`fillfactor = 100` mặc định:** Không chừa khoảng trống trên trang 8KB cho các ví hot cập nhật nhiều lần liên tiếp trước khi `autovacuum` kịp dọn!
- **Cách sửa triệt để để `n_tup_hot_upd > 85%`:**
  1. **Gỡ bỏ index `idx_wallet_last_tx` trên bảng `wallet_accounts`** (hoặc tách lịch sử giao dịch sang bảng `wallet_transactions (id, wallet_id, created_at)` append-only vốn là nơi tra cứu lịch sử chuẩn hơn!).
  2. **Chỉnh `ALTER TABLE wallet_accounts SET (fillfactor = 75);`** (sau đó chạy `VACUUM FULL` hoặc `pg_repack` offline/online để sắp xếp lại trang chừa 25% trống) kết hợp cấu hình `autovacuum_vacuum_scale_factor = 0.02` cho bảng ví nóng để dọn rác sớm!

**2. Sự cố 2 (`GET /api/v1/orders` tốn 420 ms do TOAST `rawWebhookPayload`):**
- **Cơ chế bên dưới:** Chuỗi webhook `45 KB` vượt ngưỡng TOAST `~2 KB` nên đã được PostgreSQL nén (`EXTENDED`) và đẩy sang bảng `pg_toast_*`. Lỗi nằm ở câu query `findTop50...` trả về cả JPA Entity `OrderEntity` (**`SELECT *, incl. raw_webhook_payload`**), ép PostgreSQL vừa phải nhảy 50 lần sang trang `pg_toast_*` vừa giải nén `50 * 45 KB ≈ 2.25 MB` mỗi trang danh sách!
- **Cách sửa sạch:**
  1. Ở API danh sách, viết **JPA DTO / Interface Projection** (`SELECT new com.app.OrderSummaryDto(o.id, o.merchantId, o.status, o.total, o.createdAt) ...`) — loại bỏ hoàn toàn cột `rawWebhookPayload` khỏi `SELECT` để PostgreSQL **chỉ đọc trang Heap chính (hoặc Index-Only Scan)** không chạm vào TOAST!
  2. Hoặc tách cột `rawWebhookPayload` sang bảng riêng `order_webhook_payloads (order_id PK, payload TEXT)` quan hệ 1-1 để tránh `SELECT *` vô tình làm chậm mọi query khác.
</details>

---

## Đáp án Self-check (`README.md`)

### SC1
<details><summary>Xem đáp án</summary>

Một trang Heap chuẩn dài **`8,192 bytes` (`8 KB`)**: đầu trang là **`PageHeaderData` (`24B`)** + mảng **`Line Pointers` (`4B`)** tăng từ `pd_lower` xuống; đáy trang là **`Heap Tuples`** chèn ngược từ `pd_upper` lên; ở giữa là `Free Space`.
Trong Tuple Header (`24B`): **`t_xmin`** là Tx ID tạo ra bản ghi; **`t_xmax`** là Tx ID xóa/thay thế nó (`0` = còn sống); **`t_ctid`** là cặp `(page, offset)` trỏ vị trí vật lý của phiên bản tiếp theo (hoặc chính nó nếu mới nhất).
</details>

---

### SC2
<details><summary>Xem đáp án</summary>

Để hỗ trợ MVCC nhiều snapshot đọc đồng thời mà **không cần Undo Log**, `UPDATE` trong PostgreSQL giữ nguyên bản cũ (gán `t_xmax = currentTx`, đổi `t_ctid` trỏ bản mới) và **append một Heap Tuple hoàn toàn mới** (`t_xmin = currentTx`, `t_xmax = 0`). Nếu `ROLLBACK`, PostgreSQL **chỉ cần đánh dấu `currentTx = ABORTED` trong trạng thái transaction (`pg_xact`)** trong vài ms mà không phải khôi phục lại byte nào trong Heap!
</details>

---

### SC3
<details><summary>Xem đáp án</summary>

**HOT Update (*Heap-Only Tuple*):** Khi sửa cột **KHÔNG có trong bất kỳ index nào** (điều kiện 1) và **còn đủ chỗ trống trên CÙNG trang 8KB** (điều kiện 2), bản mới được ghi trên chính trang đó (`HEAP_ONLY_TUPLE`) nối từ `t_ctid` bản cũ mà **KHÔNG cần cập nhật bất kỳ Index nào**! Hạ `fillfactor` từ `100` xuống `70–85` chừa sẵn 15–30% khoảng trống mỗi trang giúp HOT Update hoạt động thay vì tràn sang trang mới.
</details>

---

### SC4
<details><summary>Xem đáp án</summary>

Khi tổng kích thước bản ghi vượt ngưỡng **`~2 KB`**, PostgreSQL dùng chiến lược **TOAST** (`EXTENDED` mặc định) nén giá trị lớn và cắt từng mảnh `~2 KB` sang bảng phụ **`pg_toast.pg_toast_<oid>`**, chỉ giữ một **`TOAST Pointer` (`18 bytes`)** trong bảng chính. Nhờ vậy `SELECT id, status` không hề đọc tới các trang `pg_toast`, giữ nguyên tốc độ quét Heap cực nhanh.
</details>

---

### SC5
<details><summary>Xem đáp án</summary>

Vì `ctid` chỉ là địa chỉ tọa độ vật lý tạm thời (`(page, offset)`). Mỗi lần bản ghi bị `UPDATE` không theo chỗ cũ (hoặc sau `VACUUM FULL` / `pg_repack`), `ctid` cũ sẽ đổi sang vị trí mới và slot cũ bị tái sử dụng cho dòng dữ liệu hoàn toàn khác! Luôn dùng **Primary Key logic (`id`)** để tham chiếu bền vững.
</details>
