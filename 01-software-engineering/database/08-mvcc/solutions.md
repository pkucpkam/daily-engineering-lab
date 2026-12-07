# DB-08 · Đáp án — MVCC: xmin, xmax, snapshot

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:** Snapshot `1200:1205:1200,1202` có `xmin = 1200`, `xmax = 1205`, và `xip_list = {1200, 1202}` (hai giao dịch đang chạy dở tại khoảnh khắc chụp snapshot).

1. `t_xmin = 1199`: **HIỂN THỊ** (`1199 < xmin = 1200` → đã commit trước snapshot).
2. `t_xmin = 1200`: **KHÔNG HIỂN THỊ** (dù `< xmax`, nhưng `1200 ∈ xip_list`, tức tại thời điểm chụp snapshot giao dịch `1200` vẫn đang chạy chưa commit!).
3. `t_xmin = 1201`: **HIỂN THỊ** (`1200 <= 1201 < 1205` và **`1201 ∉ xip_list`** → đã kết thúc/commit trước khoảnh khắc chụp snapshot!).
4. `t_xmin = 1202`: **KHÔNG HIỂN THỊ** (`1202 ∈ xip_list` → đang chạy tại thời điểm chụp snapshot).
5. `t_xmin = 1205`: **KHÔNG HIỂN THỊ** (`t_xmin >= xmax = 1205` → sinh ra *sau* snapshot).

**Vì sao câu trả lời sai phổ biến sai:** Nhiều người thấy `1200:1205:...` liền tưởng mọi số `< 1205` đều hiển thị và quên kiểm tra `xip_list = {1200, 1202}`, hoặc tưởng `t_xmin = 1205` nằm trong khoảng `<= xmax` nên được nhìn thấy (`xmax` là *first unassigned XID*, tức **độc quyền — strictly less than `xmax`**!).
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
- Khi câu lệnh `COMMIT` chạy, PostgreSQL chỉ ghi một **bản ghi `COMMIT` vào WAL** và cập nhật 2 bit trạng thái của XID `736` trong bảng **`pg_xact` (clog)** — nó **không quét lại hàng nghìn/hàng triệu heap pages** đã bị `UPDATE`/`INSERT` để sửa `t_infomask` của từng dòng (nếu quét lại, `COMMIT` sẽ cực chậm!).
- Nhiệm vụ gắn **hint bit (`HEAP_XMIN_COMMITTED` = `0x100`)** được trì hoãn giao cho **reader đầu tiên** ghé qua trang heap đó và tra `pg_xact` thành công!
- *Hệ quả phụ thú vị:* Một câu `SELECT` đọc qua các trang vừa mới insert/commit vẫn có thể **đánh dấu buffer page là dirty** để ghi xuống hint bit đó!
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:** `TxA` ở thời điểm `t3` sẽ nhìn thấy giá trị **`500`**!

**Giải thích:**
- Trong PostgreSQL, câu lệnh `BEGIN ISOLATION LEVEL REPEATABLE READ;` mới chỉ khởi tạo trạng thái transaction — **nó CHƯA lấy Snapshot**!
- Snapshot của `REPEATABLE READ` chỉ được chụp tại thời điểm thực thi **câu query đầu tiên** (ở `t3`, tức *sau* khi `TxB` đã `COMMIT` tại `t2`).
- Nếu muốn đảm bảo `TxA` nhìn thấy dữ liệu tại đúng mốc `t1`, ứng dụng bắt buộc phải chạy ngay một câu truy vấn (VD `SELECT 1;` hay câu `SELECT` đầu tiên) tại `t1`.
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **PostgreSQL (`O(1)` ngay lập tức):** Mọi phiên bản dữ liệu mới nằm trực tiếp trong heap với `t_xmin = XID`. Khi gọi `ROLLBACK`, PostgreSQL chỉ đánh dấu `XID = ABORTED` trong `pg_xact` (tốn vài microsecond!). **Chi phí bị trì hoãn** là 2 triệu dòng rác (*dead tuples*) vẫn nằm lại trong heap pages và index — về sau **`VACUUM`** (hoặc HOT page pruning) phải dọn dẹp chỗ trống này!
- **MySQL InnoDB (`O(N)` chậm):** Vì InnoDB đã ghi đè dữ liệu mới lên clustered B+Tree và đẩy dữ liệu cũ ra Undo Log, khi `ROLLBACK` InnoDB buộc phải **lội ngược Undo Log hoàn tác toàn bộ 2,000,000 bản ghi về nguyên trạng** ngay trước khi `ROLLBACK` kết thúc — có thể mất hàng chục giây đến hàng phút (và tương tự khi crash recovery)!
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:** **Sai.**

**Giải thích:**
- Đúng là `SELECT` thường không chặn `INSERT`/`UPDATE`/`DELETE` nhờ MVCC.
- Tuy nhiên mọi câu `SELECT` đều giữ khóa bảng mức **`AccessShareLock`**. Khóa này xung đột trực tiếp với **`AccessExclusiveLock`** mà các lệnh **`ALTER TABLE`, `TRUNCATE`, `VACUUM FULL`, `DROP TABLE`, `REINDEX`** yêu cầu.
- Khi đó, `SELECT` dài chặn đứng `ALTER TABLE`, và toàn bộ kết nối đọc/ghi khác tới sau `ALTER TABLE` sẽ bị **chặn dây chuyền** phía sau hàng đợi lock! Ngoài ra transaction `SELECT` lâu còn gián tiếp chặn `VACUUM` nâng `OldestXmin`.
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Hướng giải:**
```java
// Chạy 3 luồng đồng thời trong Java / hoặc 4 terminal psql:
// t1: reader1 giữ BEGIN; SELECT balance FROM mvcc_accounts;
// t2 (t+20ms): ddl chạy SET LOCAL lock_timeout = '500ms'; ALTER TABLE mvcc_accounts ADD COLUMN kyc_verified BOOLEAN DEFAULT false;
// t3 (t+60ms): newReader chạy SET LOCAL lock_timeout = '400ms'; SELECT balance FROM mvcc_accounts WHERE id = 1;
// t4 (t+120ms): admin kiểm tra pg_locks:
```
Kết quả quan sát từ `SELECT pid, mode, granted, pg_blocking_pids(pid) FROM pg_locks WHERE relation = 'mvcc_accounts'::regclass;` tại thời điểm `120ms`:

| Role | `mode` | `granted` | `pg_blocking_pids(pid)` | Giải thích |
| :--- | :--- | :---: | :--- | :--- |
| `reader1` | `AccessShareLock` | `true` | `{}` | Đang nắm khóa đọc chưa commit |
| `ddl` (`ALTER TABLE`) | `AccessExclusiveLock` | **`false`** | `{pid_reader1}` | Đang chờ `reader1` thả `AccessShareLock` |
| `newReader` (`SELECT`) | `AccessShareLock` | **`false`** | **`{pid_ddl}`** | Dù cùng tương thích với `reader1`, nhưng **phải xếp hàng SAU `AccessExclusiveLock` đang chờ**! |
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Hướng giải & Kết quả quan sát từ `inspectPageZero` sau 4 lần `UPDATE` nối tiếp:**
Page 0 sẽ chứa **5 dòng vật lý (`lp=1..5`)**:
- `lp=1`: `tXmin=735, tXmax=736, tCtid=(0,2)` (chết)
- `lp=2`: `tXmin=736, tXmax=737, tCtid=(0,3)` (chết)
- `lp=3`: `tXmin=737, tXmax=738, tCtid=(0,4)` (chết)
- `lp=4`: `tXmin=738, tXmax=739, tCtid=(0,5)` (chết)
- **`lp=5`**: **`tXmin=739, tXmax=0, tCtid=(0,5)`** (**đây là phiên bản DUY NHẤT còn sống**: `t_xmax = 0` và `t_ctid` tự trỏ về chính vị trí `(0,5)` của nó!)

Tất cả các bản ghi `1..4` không bị xóa khỏi page 0 cho tới khi **HOT pruning** (khi page gần đầy/có query chạm trang sau khi `OldestXmin` tiến qua `739`) hoặc **`VACUUM`** đi qua đánh dấu `lp=1..4` trống/dead!
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Hướng giải:**
```java
public class FullMvccVisibilityDecoder {
    public static boolean isVisible(long currentTxXid,
                                    long snapXmin, long snapXmax, long activeXidInSnap,
                                    long tupleXmin, boolean xminCommitted,
                                    long tupleXmax, boolean xmaxCommitted, boolean xmaxAborted) {
        boolean creatorVisible = (tupleXmin == currentTxXid)
                || (xminCommitted && tupleXmin < snapXmax && tupleXmin != activeXidInSnap);
        if (!creatorVisible) {
            return false;
        }
        if (tupleXmax == 0 || xmaxAborted) {
            return true;
        }
        if (tupleXmax == currentTxXid) {
            return false; // Chính mình vừa DELETE/UPDATE tuple này
        }
        boolean deleterCommittedBeforeSnap = xmaxCommitted && tupleXmax < snapXmax && tupleXmax != activeXidInSnap;
        return !deleterCommittedBeforeSnap;
    }

    public static void main(String[] args) {
        System.out.println("Self uncommitted insert -> " + isVisible(105, 102, 105, -1, 105, false, 0, false, false));
        System.out.println("Self deleted uncommitted -> " + isVisible(105, 102, 105, -1, 100, true, 105, false, false));
        System.out.println("Aborted delete by tx 104 -> " + isVisible(106, 102, 105, -1, 100, true, 104, false, true));
        System.out.println("Other uncommitted insert -> " + isVisible(106, 102, 105, 105, 105, false, 0, false, false));
    }
}
```
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án sự cố PROD-3402:**

**1. Chuỗi tắc nghẽn (`Lock Queue Amplification`) & lý do CPU tụt xuống `2%`:**
- Nhân viên vận hành (`report PID`) giữ **`AccessShareLock`** trên `orders` trong 12 phút.
- Flyway chạy `ALTER TABLE orders ...` yêu cầu **`AccessExclusiveLock`** (xung đột với `AccessShareLock`) → Flyway đứng chờ `report PID`.
- Vì hàng đợi lock của PostgreSQL ưu tiên tránh bỏ đói (*lock starvation*) cho request `AccessExclusiveLock` đang chờ sẵn: **mọi câu `SELECT` (`AccessShareLock`) và `INSERT/UPDATE` (`RowExclusiveLock`) mới đến của 4 service thanh toán đều BỊ CHẶN PHÍA SAU Flyway PID**!
- `200+` kết nối DB đều đang ở trạng thái **`active / waiting on relation Lock` (ngủ chờ)** → không tiêu tốn chu kỳ CPU thực thi query → CPU DB rơi tụt về `2%` trong khi toàn bộ API bên ngoài trả 504!

**2. Truy vấn cứu hỏa khẩn cấp trong 5 giây:**
```sql
-- Tìm root blocker (khối đang nắm lock gây tắc dây chuyền nhưng không bị ai chặn)
SELECT pid, usename, application_name, state,
       now() - query_start AS duration,
       pg_blocking_pids(pid) AS blocked_by,
       wait_event_type, wait_event,
       left(query, 100) AS query_text
FROM pg_stat_activity
WHERE state <> 'idle'
ORDER BY cardinality(pg_blocking_pids(pid)) ASC, duration DESC;
```
- **Giải cứu tức thời an toàn nhất:** `SELECT pg_cancel_backend(<flyway_pid>);` (hoặc `pg_terminate_backend` với `<flyway_pid>` nếu chỉ muốn app sống lại ngay — hàng đợi 200 connection lập tức thông trong < 100 ms!). Nếu có quyền dừng report, hủy luôn `<report_pid>` trước khi deploy lại Flyway.

**3. Quy trình chuẩn (3+ quy tắc bảo vệ pipeline DDL):**
1. **Bắt buộc `SET lock_timeout = '2000ms';` trong mọi script migration** (+ cơ chế retry 3–5 lần cách nhau vài giây ở CI/CD): nếu có report dài đang giữ lock, DDL sẽ chủ động fail sạch sau `2 giây` thay vì kẹt ngang hàng đợi đánh sập cả app!
2. **Đặt `statement_timeout`** cho cả DB user chạy báo cáo / analytics (hoặc đẩy toàn bộ report dài sang **Read Replica**).
3. **Các luật migration zero-downtime bắt buộc:**
   - Thêm index dùng **`CREATE INDEX CONCURRENTLY`** (chú ý Flyway tắt transaction wrapper cho câu này).
   - Thêm constraint (`CHECK`, `FOREIGN KEY`) dùng **`NOT VALID`** trước rồi **`VALIDATE CONSTRAINT`** sau (`ShareUpdateExclusiveLock` — **không chặn đọc/ghi!**).
   - Tránh `ALTER COLUMN TYPE` hay `ADD COLUMN ... DEFAULT <volatile/PG < 11>` trên bảng lớn.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. **Header tuple khi UPDATE:** `t_xmin` là XID tạo tuple; `t_xmax` đánh dấu XID xóa/sửa (`0` khi còn sống); `t_ctid` là địa chỉ vật lý nối sang phiên bản mới (`(0,2)` sau update); `t_infomask` chứa các *hint bits* (như `0x100` `HEAP_XMIN_COMMITTED`) được reader đầu tiên gắn để không phải tra `pg_xact` lặp lại.
2. **Giải mã `736:740:736,738`:** `xmin=736` (mọi XID < 736 đã kết thúc), `xmax=740` (mọi XID >= 740 chưa tồn tại lúc chụp), `xip_list={736, 738}` (đang chạy dở lúc chụp snapshot). Với tuple `t_xmin=738, t_xmax=0` dù 738 vừa commit ngay sau snapshot, vì `738 ∈ xip_list` tại thời điểm chụp snapshot nên **VÔ HÌNH** với snapshot đó!
3. **Thời điểm chụp Snapshot:** `READ COMMITTED` chụp mới trước **từng câu SQL**; `REPEATABLE READ` chụp **1 lần duy nhất ở câu truy vấn đầu tiên** sau `BEGIN` (KHÔNG phải lúc gõ `BEGIN`!). Nếu `BEGIN` rồi đứng chờ 5 giây mới chạy `SELECT`, dữ liệu commit trong 5 giây đó vẫn lọt vào snapshot.
4. **Reader vs Writer:** Với DML thông thường, đọc-ghi **không bao giờ block nhau** (MVCC). Ngoại lệ lớn nhất là `SELECT` giữ `AccessShareLock` chặn đứng DDL `ALTER TABLE` (`AccessExclusiveLock`), làm toàn bộ các truy vấn đến sau bị kẹt dây chuyền sau hàng đợi lock; ngoài ra `SELECT ... FOR UPDATE` khóa ở tầng dòng, và long-running transaction cản `VACUUM` dọn dead tuple.
5. **PG MVCC vs Undo Log:** PG lưu các version ngay trong heap (`append-only`), nên **`ROLLBACK` tức thì $O(1)$** (chỉ ghi `ABORT` vào `pg_xact`) nhưng sinh rác heap/index cần `VACUUM`. Undo Log ghi đè bản mới tại chỗ và đẩy bản cũ sang Undo segment, nên bảng chính gọn hơn nhưng **`ROLLBACK` chậm $O(N)$** do phải undo từng thay đổi.
</details>
