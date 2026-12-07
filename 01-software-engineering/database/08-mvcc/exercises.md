# DB-08 · Bài tập — MVCC: xmin, xmax, snapshot

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nhớ & hiểu khái niệm | 5 | 20' |
| 🟡 L2 — Apply | Soi `heap_page_items`, snapshot & lock queue | 3 | 60–90' |
| 🔴 L3 — Deep | Sự cố lock queue / `ROLLBACK` / MVCC production | 1 | 2h |

---

## 🟢 L1 — Recall

### E1. Giải mã một Snapshot `1200:1205:1200,1202`
Cho chuỗi snapshot trả về từ `pg_current_snapshot()`: **`1200:1205:1200,1202`**, và cả 5 transaction `1199..1205` tại thời điểm kiểm tra *đều đã commit xong*.
Các tuple có `t_xmin` (với `t_xmax = 0`) sau đây có hiển thị với snapshot trên không? Giải thích từng dòng:
1. `t_xmin = 1199`
2. `t_xmin = 1200`
3. `t_xmin = 1201`
4. `t_xmin = 1202`
5. `t_xmin = 1205`

### E2. Hint bits (`t_infomask`) trong `heap_page_items`
Trong lab `[2]` và `[3]` ([MvccLabRunner.java](./lab/src/main/java/com/lab/db/MvccLabRunner.java)), ngay sau khi Writer (`xid=736`) `COMMIT`, tại sao `lp=1` từ `infomaskHex=2` chỉ chuyển sang `infomaskHex=102` (bật bit `HEAP_XMIN_COMMITTED`) **sau khi reader chạy câu `SELECT` đọc qua trang đó** chứ không tự bật ngay trong câu `COMMIT`? Điều này liên quan gì đến bước dọn dẹp / dirty page?

### E3. Snapshot lúc `BEGIN` hay lúc `SELECT` đầu tiên?
Xem kịch bản 2 session dưới đây:
```text
t1: TxA chạy BEGIN ISOLATION LEVEL REPEATABLE READ;  (không chạy query nào nữa!)
t2: TxB chạy UPDATE accounts SET balance = 500 WHERE id = 1; COMMIT;
t3: TxA chạy SELECT balance FROM accounts WHERE id = 1;
```
Ở thời điểm `t3`, `TxA` nhận kết quả là giá trị cũ trước `t1` hay `500`? Tại sao?

### E4. Vì sao `ROLLBACK` trên PostgreSQL nhanh $O(1)$ hơn MySQL InnoDB?
Nếu cả PostgreSQL và MySQL InnoDB đều vừa chạy `UPDATE` trên `2,000,000` dòng rồi gặp lệnh `ROLLBACK`, điều gì xảy ra bên trong mỗi engine khiến thời gian hoàn tất `ROLLBACK` khác nhau một trời một vực — và chi phí "bị trì hoãn" của PostgreSQL đi đâu mất?

### E5. Khi nào `SELECT` thực sự chặn được `UPDATE` / `ALTER TABLE`?
Đúng hay Sai + Giải thích: *"Vì PostgreSQL dùng MVCC nên một câu `SELECT` thông thường không bao giờ có thể gây chậm hoặc chặn một thao tác ghi / bảo trì bảng khác trong DB."*

---

## 🟡 L2 — Apply

### E6. Thực nghiệm `pg_locks`: chứng minh Lock Queue Amplification do `ALTER TABLE`
**Bối cảnh:** Trong [`MvccLabRunner.java`](./lab/src/main/java/com/lab/db/MvccLabRunner.java) phần `[4]`, mới chỉ thử nghiệm 2 session (`readerRr` giữ `AccessShareLock` chặn `ALTER TABLE` dùng `AccessExclusiveLock`).
**Yêu cầu:**
1. Mở rộng thành **3 connection song song** trên `MvccSnapshotLab` (hoặc 3 cửa sổ `psql` qua `scripts/mvcc-sessions.sql`):
   - Connection 1 (`reader1`): `BEGIN; SELECT * FROM mvcc_accounts;` (giữ mở, chưa commit).
   - Connection 2 (`ddl`): `ALTER TABLE mvcc_accounts ADD COLUMN kyc_verified BOOLEAN DEFAULT false;` (bị treo chờ Connection 1).
   - Connection 3 (`newSelect` hoặc `newUpdate`): chạy `SELECT balance FROM mvcc_accounts WHERE id = 1;` **SAU** khi Connection 2 bắt đầu chờ!
2. Truy vấn `SELECT pid, mode, granted, pg_blocking_pids(pid) FROM pg_locks WHERE relation = 'mvcc_accounts'::regclass;` từ connection thứ 4.
3. Chụp/ghi lại output `granted=false` và `pg_blocking_pids` chứng minh **`newSelect` cũng bị treo dây chuyền dù nó chỉ muốn `AccessShareLock`!**
**Tiêu chí hoàn thành:**
- [ ] Ghi được bảng `pg_locks` có đủ 3 lock: `granted=true` (reader1), `granted=false` (ddl bị reader1 chặn), `granted=false` (reader2/writer bị ddl chặn!)
- [ ] Đặt `lock_timeout` hợp lý để không bị treo vĩnh viễn trong test tự động

<details><summary>💡 Hint</summary>

Để test không treo mãi khi viết bằng Java `ExecutorService`, chạy Connection 2 (`ddl`) và Connection 3 (`newSelect`) trên 2 thread riêng với `SET LOCAL lock_timeout = '300ms'` trên Connection 3 (còn Connection 2 chờ `500ms`), và ở main thread sau ~`100ms` quét bảng `pg_locks`! Khi đó tại thời điểm `100ms`, bạn sẽ bắt trọn khoảnh khắc **cả `ddl` lẫn `newSelect` đều có `granted = false`!**
</details>

### E7. Quan sát `t_ctid` chuỗi dài (Tuple Update Chain) và `xmin`/`xmax`
**Bối cảnh:** Trong lab, ta mới chạy `UPDATE` 1 lần nên `lp=1 -> (0,2)`.
**Yêu cầu:**
1. Dùng [`MvccSnapshotLab.java`](./lab/src/main/java/com/lab/db/MvccSnapshotLab.java) thực hiện `UPDATE mvcc_accounts SET balance = balance + 100 WHERE id = 1;` **4 lần liên tiếp** trong 4 transaction khác nhau (chưa chạy `VACUUM`).
2. Gọi `inspectPageZero(conn)` in ra danh sách `lp`, `t_xmin`, `t_xmax`, `t_ctid`, `infomaskHex`.
3. Vẽ tay hoặc mô tả chuỗi con trỏ `lp=1 -> lp=2 -> lp=3 -> lp=4 -> lp=5`, chỉ rõ **chỉ bản ghi nào đang còn sống (`t_xmax=0`)** và chứng minh cả **5 bản ghi vật lý vẫn chiếm chỗ trên page 0**.
**Tiêu chí hoàn thành:**
- [ ] In được đủ 5 `HeapTupleVersion` trên page 0
- [ ] Giải thích chính xác ý nghĩa giá trị `t_ctid` ở phần tử cuối cùng (`(0,5)`) so với các phần tử chết phía trước

<details><summary>💡 Hint</summary>

Cập nhật bảng không có `index` trên cột `balance` và trang còn trống nhiều (`fillfactor=100`, chỉ 1 row), nên các tuple mới tiếp tục nằm trên **cùng page 0 (HOT Update!)** — đó là lý do `lp=1, 2, 3, 4, 5` nối đuôi nhau ngay trên page `0`! Xem lại `t_infomask2` ở [DB-01](../01-storage-page-heap-toast/README.md) nếu muốn đối chiếu cờ `HEAP_HOT_UPDATED`.
</details>

### E8. Mở rộng `MvccVisibilityDecoder.java` hỗ trợ trường hợp "tự mình nhìn thấy bản ghi mình vừa ghi" & `t_xmax` đã Abort
**Bối cảnh:** Hàm `isVisible` trong [`solutions/MvccVisibilityDecoder.java`](./lab/solutions/MvccVisibilityDecoder.java) hiện mới xử lý giả sử `tupleXmin` không thuộc về chính transaction hiện tại (`currentXid`), và giả sử nếu `tupleXmax != 0` thì check commit chứ chưa truyền flag `xmaxAborted` rõ ràng.
**Yêu cầu:**
1. Bổ sung tham số `long currentTxXid` và `boolean xmaxAborted`:
   - Nếu `tupleXmin == currentTxXid`: vẫn phải thấy dữ liệu **chính mình vừa INSERT/UPDATE** (chưa commit) nếu không bị chính mình xóa sau đó!
   - Nếu `tupleXmax != 0 && xmaxAborted`: coi như chưa ai xóa → tuple **vẫn visible**!
2. Chạy kiểm tra tối thiểu 4 test cases in ra terminal qua JDK 21.
**Tiêu chí hoàn thành:**
- [ ] Chạy được độc lập bằng `java ...`
- [ ] Xử lý đúng cả case "tự đọc ghi chưa commit của chính mình" và "người xóa trước đó đã `ROLLBACK`"

<details><summary>💡 Hint</summary>

Nhớ rằng khi tự mình xóa (`tupleXmax == currentTxXid`), tuple đó ẩn với chính mình ngay lập tức dù transaction hiện tại chưa commit; nhưng khi một transaction *khác* (`tupleXmax != currentTxXid`) vừa cập nhật rồi gọi `ROLLBACK` (`xmaxAborted == true`), trạng thái trong `pg_xact` là `ABORTED` (hoặc `t_infomask` có bit `HEAP_XMAX_INVALID`) nên tuple cũ hoàn toàn hợp lệ với mọi snapshot!
</details>

---

## 🔴 L3 — Deep

### E9. Khủng hoảng 15 phút sập API vì "một câu SELECT đọc báo cáo" + Flyway Migration
**Tình huống (Ticket PROD-3402):**
Trong đợt deploy ban ngày (deploy rolling zero-downtime thông qua Flyway chạy SQL migration trước khi khởi động app mới), script Flyway chỉ chứa một lệnh nhỏ tưởng vô hại:
```sql
ALTER TABLE orders ADD COLUMN promo_code VARCHAR(32);
```
Bảng `orders` có `20M` rows. Tại thời điểm deploy:
- Một nhân viên vận hành đang chạy report chậm `SELECT ... FROM orders JOIN ...` kéo dài 12 phút (không ghi gì, chỉ đọc).
- Ngay giây thứ 2 sau khi Flyway chạy `ALTER TABLE`, **toàn bộ 4 service thanh toán và đặt hàng (`200+` connections) đồng loạt timeout HTTP 504**, HikariCP pool 100% `active/pending`, CPU của PostgreSQL lại rơi tụt xuống `2%`!

**Yêu cầu:**
1. Vẽ hoặc mô tả chuỗi blocked lock trong PostgreSQL (`pid` report → `pid` Flyway → `200` `pid` ứng dụng đọc/ghi) và giải thích **tại sao CPU DB tụt xuống 2% thay vì tăng 100%**.
2. Kiểm chứng ngay trong tình huống khẩn cấp: câu lệnh SQL nào giúp SRE nhìn ra ngay **"ai đang chặn tất cả mọi người"** trong 5 giây? Cách giải cứu an toàn nhất?
3. Thiết kế **quy trình chuẩn cho Flyway / Liquibase migrations** trên PostgreSQL production (gồm cấu hình timeout, cơ chế retry, và các loại `ALTER TABLE` được phép vs cấm chạy trực tiếp không có `NOT VALID` / `CONCURRENTLY`).

**Tiêu chí hoàn thành:**
- [ ] Chỉ ra đúng cơ chế Lock Queue Amplification (`AccessShareLock` -> `AccessExclusiveLock` -> mọi lock tiếp theo chờ sau queue)
- [ ] Đưa ra được query chẩn đoán chuẩn dùng `pg_blocking_pids(pid)` / `pg_stat_activity`
- [ ] Đề xuất ít nhất 3 quy tắc bảo vệ pipeline migration

<details><summary>💡 Hint</summary>

1. CPU DB tụt xuống **2%** vì `200+` kết nối DB đều đang **ngủ (waiting on lock)** — không tiêu tốn CPU chạy query nào cả!
2. Đừng vội `pg_terminate_backend` giết app services hay restart DB: chỉ cần tìm **root blocker** (câu `SELECT` báo cáo 12 phút không bị ai block `cardinality(pg_blocking_pids(pid)) = 0` nhưng đang block Flyway `ALTER TABLE` — hoặc tạm hủy Flyway `ALTER TABLE` để hàng đợi 200 connection xả ngay lập tức trong 100 ms!).
3. Ở tầng Flyway/PostgreSQL: luôn bắt buộc **`SET lock_timeout = '2000ms';`** kèm vòng lặp retry, và chú ý `ALTER TABLE ADD COLUMN ... DEFAULT ...` (trên PG < 11 viết lại cả bảng 20M dòng; từ PG 11+ với constant non-volatile default thì instant metadata change nhưng vẫn cần xin `AccessExclusiveLock`!).
</details>
