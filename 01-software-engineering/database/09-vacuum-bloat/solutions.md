# DB-09 · Đáp án — VACUUM, autovacuum & bloat

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:** **Không — `heapBytes` sẽ KHÔNG tăng vọt lên `24 MB`**, nó vẫn giữ ở mức **`~12 MB` (`12,181,504` bytes)** cho tới khi `40,000` dòng mới lấp đầy lại ~`11 MB` khoảng trống trong FSM!

**Giải thích:**
- Trong bước `[4]` của lab, plain `VACUUM` đã giải phóng **`freeSpaceBytes = 11,034,412` B** (`~10.5 MB` trống trải khắp các page `0..N`) và ghi nhận toàn bộ bản đồ chỗ trống này vào file **Free Space Map (`_fsm` fork)**.
- Khi bạn `INSERT` `40,000` dòng mới (~`8.5–9 MB`), PostgreSQL hỏi `_fsm` trước thay vì mở rộng thêm OS block mới ở cuối file → toàn bộ dòng mới được nhét vừa khít vào chỗ trống cũ của `50,000` dead tuples đã dọn!
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:** Vì **`REPEATABLE READ` cấp một Snapshot (`BackendXmin`) ngay tại câu `SELECT COUNT(*) FROM bloat_orders` đầu tiên**, và giữ nguyên snapshot đó cho đến khi `COMMIT`/`ROLLBACK`.

**Giải thích:**
- Bất kỳ dòng nào bị `UPDATE`/`DELETE` **SAU** thời điểm `staleTx` lấy snapshot đều có `t_xmax >= staleTx.xmax`. Trong thế giới của `staleTx`, **các phiên bản cũ của các dòng đó vẫn đang CÒN SỐNG** (nếu `staleTx` chạy lại một `SELECT` khác, nó bắt buộc phải nhìn thấy các phiên bản cũ đó!).
- PostgreSQL tổng hợp giá trị nhỏ nhất của mọi `xmin` đang hoạt động trên toàn cluster gọi là **`OldestXmin`**. `VACUUM` bị nghiêm cấm xóa bất kỳ tuple nào có `t_xmax >= OldestXmin` — do đó **chỉ một giao dịch chỉ đọc quên đóng thôi là đủ làm tê liệt công việc dọn rác trên toàn database!**
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Ngưỡng `autovacuum` dọn dead tuples:
   `50 + 0.2 × 80,000,000 = 16,000,050` dead tuples!
2. Với bảng **chỉ `INSERT` (`0 DELETE/UPDATE`) trên PostgreSQL 14: CÓ, `autovacuum` VẪN CHẠY**, nhờ 2 cơ chế:
   - Từ **PostgreSQL 13+**, có thêm cặp ngưỡng **`autovacuum_vacuum_insert_threshold` (`1000`) + `autovacuum_vacuum_insert_scale_factor` (`0.2` = `20%`)**: cứ thêm `16,000,000` dòng insert mới là `autovacuum` tự chạy để cập nhật **Visibility Map (`_vm`)** và **`FREEZE`** tuple mới!
   - Ngoài ra, ngay cả khi tắt `insert_scale_factor` (hoặc trên PG < 13), khi tuổi giao dịch chạm **`autovacuum_freeze_max_age` (`200M`)**, emergency anti-wraparound vacuum vẫn tự kích hoạt.
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:** **Sai nghiêm trọng.**

**Giải thích:**
- `VACUUM FULL orders` **không phải `VACUUM` chạy nhanh** — nó viết lại **100% toàn bộ bảng + tất cả các index** sang file vật lý mới từ đầu. Với `20 GB` dữ liệu còn sống + build lại toàn bộ index, thao tác này có thể kéo dài từ hàng chục phút đến hàng giờ (chưa kể cần thêm ~20–30 GB ổ đĩa trống tạm thời).
- Chí mạng hơn: `VACUUM FULL` giữ khóa **`AccessExclusiveLock`** trên `orders` trong suốt thời gian chạy — nghĩa là **chặn 100% cả đọc (`SELECT`) lẫn ghi (`INSERT/UPDATE/DELETE`)**! Ngay cả "giờ vắng buổi trưa" cũng đồng nghĩa với **downtime hoàn toàn** của bảng `orders`. Giải pháp đúng trên production là **`pg_repack`** + `REINDEX INDEX CONCURRENTLY`.
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:** Hai thủ phạm phổ biến ngoài `idle in transaction` trên `pg_stat_activity`:
1. **Prepared Transactions bị bỏ rơi (2-Phase Commit — `pg_prepared_xacts`):** Transaction chạy `PREPARE TRANSACTION 'gid'` rồi app crash không gọi `COMMIT PREPARED` hoặc `ROLLBACK PREPARED`. Nó không còn hiển thị trong `pg_stat_activity` nhưng **vẫn giữ khóa và ghim `xmin` vô thời hạn** cho tới khi bạn rollback thủ công (`ROLLBACK PREPARED '<gid>';`).
2. **Replication Slots (`pg_replication_slots`) — đặc biệt Physical Standby bật `hot_standby_feedback = on` (giữ `xmin` của query dài trên replica) hoặc Logical Replication Slot inactive (`catalog_xmin`):** Dù không có session nào treo trên Primary, slot vẫn ghim horizon XID từ bên ngoài!
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Hướng giải & Kết quả:**
- **Case A (`DELETE FROM tbl WHERE id > 1000`):** Xóa `90%` dữ liệu ở **đuôi file**. Các trang cuối cùng trở nên **100% trống không có bất kỳ live tuple nào**. Khi chạy plain `VACUUM tbl;`, PostgreSQL lấy `AccessExclusiveLock` tích tắc (nhanh, bỏ qua nếu bận trừ khi cần) để **cắt ngắn đuôi file (`heap_truncate`)** → **`pg_relation_size('tbl')` tụt từ `10×` xuống gần `1/10` ngay lập tức mà KHÔNG cần `VACUUM FULL`!**
- **Case B (`DELETE FROM tbl WHERE id <= 9000`):** Xóa `90%` dữ liệu ở **đầu file**, giữ lại `id 9001..10000` ở các trang cuối. Vì trang cuối cùng vẫn còn live tuples, plain `VACUUM tbl;` **KHÔNG thể cắt đuôi file** → `pg_relation_size('tbl')` **giữ nguyên 100% kích thước cũ** (chỉ biến 90% đầu thành `free_space` trong FSM)!
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Hướng giải:**
```java
public class AutovacuumOpsPlanner {
    public static void main(String[] args) {
        long rows = 50_000_000L;
        long updPerSec = 500L;
        double[] scales = {0.20, 0.01};

        for (double s : scales) {
            long threshold = Math.round(50 + s * rows);
            double hours = (double) threshold / updPerSec / 3600.0;
            double deadMb = (threshold * 250.0) / (1024 * 1024);
            System.out.printf("scale=%.2f -> trigger=%,10d dead tup | interval=%.2f h | dead_heap=%.1f MB%n",
                    s, threshold, hours, deadMb);
        }
        long xidPerSec = 3_000L;
        double freezeHours = 200_000_000.0 / xidPerSec / 3600.0;
        System.out.printf("Freeze threshold 200M XIDs @ 3000 write/s -> %.2f hours%n", freezeHours);
    }
}
```
- `scale=0.20`: `10,000,050` dead tuples → **`5.56 giờ`** mới chạy 1 lần, tích lũy **`~2,384 MB` (`~2.3 GB`)** chỉ riêng dead tuples chưa tính index bloat!
- `scale=0.01`: `500,050` dead tuples → **`0.28 giờ` (~16.7 phút)** dọn 1 lần, tích lũy chỉ `~119 MB`.
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Hướng giải & Kết quả quan sát:**
- Ở `VacuumBloatLab` ban đầu (có `idx_bloat_seq` và `fillfactor=100`): sau `10` lần `UPDATE`, **`indexBytes` tăng từ `188,416` B lên `1,163,264` B (`6.17×`)**.
- Khi bỏ index `idx_bloat_seq` và đặt `WITH (fillfactor = 65)`: `UPDATE seq` không còn sửa bất kỳ cột index nào và trang có sẵn 35% khoảng trống → kích hoạt **HOT Update** ([DB-01](../01-storage-page-heap-toast/README.md))! Kết quả:
  - `idx_bloat_orders_pkey` **KHÔNG nhận thêm pointer nào mới** (`indexBytes` giữ nguyên **`~188 KB`**!).
  - Trong quá trình chạy nhiều vòng update, bản thân query đọc/ghi tự thực hiện **in-page HOT pruning** thu hồi các chuỗi cũ ngay tại chỗ nên heap hầu như không phình thêm quá `~1.5×`.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án sự cố PROD-3812:**

**1. Thủ phạm thật sự khi `pg_stat_activity` trên Primary sạch bóng:**
- Hãy nhìn kỹ `pg_replication_slots`: slot **`standby_reporting` (`slot_type = physical`, `active = true`, `xmin = 2104501200`)** đang có **`xmin` thật sự** trỏ về đúng `~2 ngày trước`!
- **Cơ chế:** Read Replica `standby_reporting` đã bật **`hot_standby_feedback = on`** để tránh bị primary cancel query dài, và hiện đang có một câu **query phân tích chạy suốt 2 ngày (hoặc session `idle in transaction`) NẰM TRÊN CHÍNH REPLICA ĐÓ**. Replica định kỳ báo giá trị `xmin` cũ đó về Primary qua kết nối physical replication!
- Kết quả: Primary giữ `OldestXmin = 2104501200` dù `pg_stat_activity` trên Primary sạch trơn! Worker **`autovacuum (to prevent wraparound)`** buộc phải chạy lặp vô ích 14 tiếng đồng hồ (chỉ cập nhật những gì freeze được trước mốc `2104501200` nhưng **không thể hạ `age` qua được rào cản 2 ngày trước** và không thể dọn toàn bộ bloat sau mốc đó)!
- **Lưu ý phụ về `cdc_debezium_analytics` (`active = false`, `catalog_xmin = 2104501200`):** Logical slot đang inactive cũng giữ **`catalog_xmin`** (gây bloat system catalog + giữ WAL file cho đến khi disk đầy 100%, góp phần làm `Disk usage` vọt lên `890 GB` nếu tính cả `pg_wal/`!).

**2. Nguy cơ sống còn trước mốc `~2 tỷ` (`~2^31`):**
- Hiện tại `age = 1.45 tỷ` — chỉ còn dư địa khoảng ~`550 triệu` write transactions! Nếu vượt ngưỡng `~2 tỷ - 3 triệu`, PostgreSQL sẽ **từ chối nhận mọi lệnh ghi (`INSERT`/`UPDATE`/`DELETE`) trên toàn cluster** để chống mất dữ liệu do XID wraparound (*production hard outage!*).

**3. Quy trình xử lý khẩn cấp từng bước:**
1. **Giải phóng `OldestXmin` ngay lập tức (Bước 1 — ưu tiên số 1):**
   - SSH / kết nối trực tiếp vào **Read Replica `standby_reporting`**: tìm `SELECT pid, now() - xact_start, left(query, 80) FROM pg_stat_activity WHERE backend_xmin IS NOT NULL;` và hủy query 2 ngày đó (hoặc tạm thời tắt `hot_standby_feedback = off` + `SELECT pg_reload_conf();` trên replica để cứu Primary ngay!).
   - Xử lý luôn slot chết `cdc_debezium_analytics` (kiểm tra với team Data xem có restart connector được ngay không; nếu connector bỏ quên lâu ngày thì `SELECT pg_drop_replication_slot('cdc_debezium_analytics');` để xả ngay hàng trăm GB `pg_wal/`!).
2. **Đẩy nhanh `VACUUM (FREEZE)` kéo `datfrozenxid age` xuống an toàn (Bước 2):**
   - Trong phiên bảo trì chạy tay cho từng bảng có `age(relfrozenxid)` cao nhất với ngân sách I/O lớn hơn:
     ```sql
     SET vacuum_cost_limit = 5000;
     SET maintenance_work_mem = '1GB';
     VACUUM (FREEZE, VERBOSE) public.payments;
     ```
   - Kiểm tra lại `age(datfrozenxid)` rớt từ `1.45 tỷ` xuống dưới `200 triệu`.
3. **Thu hồi `490 GB` Bloat online sau khi qua cơn nguy kịch (Bước 3):**
   - **Không dùng `VACUUM FULL`** nếu không có cửa sổ downtime! Hãy dùng **`pg_repack`** trên các bảng phình bloat nặng và **`REINDEX INDEX CONCURRENTLY`** cho các index phình to.
4. **Phòng ngừa dài hạn:**
   - Bật `idle_in_transaction_session_timeout` & `max_standby_streaming_delay` (thay vì bật `hot_standby_feedback = on` vô thời hạn trên replica chạy report nặng), đặt **`max_slot_wal_keep_size`**, và gắn alert cảnh báo sớm khi **`max(age(datfrozenxid)) > 500,000,000`**.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. **Vì sao `VACUUM` không co `heapBytes`:** Plain `VACUUM` chỉ đánh dấu các dead tuple đã dọn là không gian trống tái sử dụng trong **Free Space Map (`_fsm`)** chứ không sắp xếp lại bảng (chỉ cắt được các trang ở tận cuối file nếu trống hoàn toàn). Cần 1 dòng sống nằm ở trang cuối thì kích thước file OS giữ nguyên; đổi lại các `INSERT` mới sau này tái sử dụng chỗ trống trong `_fsm` đó trước khi mở rộng file.
2. **3 nguồn ghim `OldestXmin`:** (a) Transaction đang mở/chạy trên Primary (`pg_stat_activity.backend_xmin`, kể cả `idle in transaction` hay `REPEATABLE READ` chỉ đọc); (b) Prepared 2PC transactions chưa commit/rollback (`pg_prepared_xacts`); (c) Replication Slots (`pg_replication_slots`: `xmin` từ `hot_standby_feedback` replica hoặc `catalog_xmin` của logical slot).
3. **Hệ lụy tx mở 3 ngày:** Ghim `OldestXmin` khiến `VACUUM` không dọn được dead tuple → bảng và index phình bloat **10×**; hỏng `all-visible` trong Visibility Map khiến `Index-Only Scan` bị `Heap Fetches`; ngăn `VACUUM` freeze XID đẩy cluster tiến tới ngưỡng dừng ghi **XID Wraparound**.
4. **Công thức `autovacuum`:** Kích hoạt khi `dead_tuples > threshold (50) + scale_factor (0.2) * reltuples` (và `insert_threshold + insert_scale_factor * reltuples` với insert từ PG 13+). Với 50 triệu rows, `20%` tương đương **10 triệu dead tuples** mới chịu chạy 1 lần — quá muộn, làm bloat và độ trễ I/O phình lớn giữa các chu kỳ.
5. **So sánh `VACUUM` vs `VACUUM FULL` vs `pg_repack`:** `VACUUM` không khóa đọc/ghi nhưng không trả disk OS (trừ tail truncation); `VACUUM FULL` trả sạch disk OS nhưng khóa **`AccessExclusiveLock`** chặn toàn bộ traffic; `pg_repack` + `REINDEX CONCURRENTLY` trả sạch disk online mà chỉ xin lock tích tắc lúc swap metadata.
</details>
