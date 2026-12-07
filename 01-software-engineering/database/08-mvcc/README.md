---
id: DB-08
title: "MVCC: xmin, xmax, snapshot"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-07]
related_lessons: []
related_existing: []
last_updated: 2026-11-28
---

# DB-08 · MVCC: xmin, xmax, snapshot

> **TL;DR** — PostgreSQL triển khai **MVCC (Multi-Version Concurrency Control)** bằng cách **giữ nhiều phiên bản tuple (`xmin`, `xmax`) nằm ngay bên trong heap pages**, không ghi đè tại chỗ như undo log của MySQL InnoDB hay Oracle. Nhờ vậy reader luôn chạy song song với DML writer mà **không bị block lẫn nhau** (ngoại trừ trường hợp hiếm khi DDL đòi `AccessExclusiveLock` đụng `AccessShareLock` của reader). Điểm phân biệt sống còn giữa hai mức cô lập phổ biến là thời điểm chụp **Snapshot**: `READ COMMITTED` lấy snapshot mới **trước từng câu SQL**, còn `REPEATABLE READ` chụp **1 snapshot duy nhất ở câu truy vấn đầu tiên** của transaction.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-07](../07-statistics-bad-plans/README.md) |

**Phạm vi bắt buộc**
- tuple versions
- snapshot
- visibility rules
- so sánh MVCC PG vs undo log (MySQL/Oracle)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Reader có bao giờ block writer trong PG không?
- Snapshot được lấy lúc nào ở READ COMMITTED vs REPEATABLE READ?

**Ý tưởng lab / demo**
- 2 session psql quan sát xmin/xmax khi update đồng thời

**Tài liệu gốc gợi ý**
- PostgreSQL Docs
- Database Internals (Petrov)
- Use The Index, Luke (use-the-index-luke.com)
- The Internals of PostgreSQL (interdb.jp)

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề: tại sao phải biết cái này?

Trong một app ngân hàng/ví điện tử, một job xuất báo cáo số dư (`SELECT ...`) chạy mất 15 phút trong giờ giao dịch cao điểm:
- Nếu chuyển từ database cũ dùng table/row lock sang PostgreSQL, nhiều người lo *"job SELECT dài 15 phút có khóa chết không cho khách chuyển tiền (`UPDATE`) không?"* — **Câu trả lời là KHÔNG (nhờ MVCC)**!
- Nhưng ngay tối hôm đó, DevOps chạy script **`ALTER TABLE accounts ADD COLUMN note TEXT`** bị treo cứng 15 phút, và **toàn bộ truy cập đọc + ghi phía sau `ALTER TABLE` đứng hình theo**! Tại sao lúc này một câu `SELECT` thông thường lại chặn đứng được cả hệ thống?
- Chưa hết, code Java mở `BEGIN` dưới chế độ `REPEATABLE READ` (hoặc `READ COMMITTED`) thấy các kết quả hoàn toàn trái ngược nhau khi đọc lại cùng một dòng dữ liệu sau khi transaction khác vừa `COMMIT`.

Hiểu `xmin`, `xmax` và **Snapshot** giúp bạn giải thích rành mạch mọi tình huống trên mà không cần đoán mò.

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung heap trong PostgreSQL như **một cuốn sổ cái ghi bút bi (append-only)**:
- Khi cập nhật số dư từ `1000` lên `1500`, PostgreSQL **không tẩy xóa số `1000` đi viết lại `1500`**. Thay vào đó, nó đánh dấu gạch chéo lên dòng cũ với chữ *"hết hiệu lực từ phiên giao dịch `XID=736` (`xmax=736`)"*, đồng thời viết một **dòng mới hoàn toàn bên dưới** ghi *"sinh ra từ `XID=736` (`xmin=736`, `balance=1500`)"*.
- Khi mỗi người đọc bước vào quầy, anh ta được phát một **tờ biên nhận thời điểm (Snapshot = `xmin:xmax:xip_list`)** ghi rõ *"lúc bạn nhìn vào sổ, mọi chữ ký trước `xmax` không nằm trong danh sách đang mở đều có hiệu lực; những chữ ký sau mốc đó hãy coi như vô hình"*.

**Chỗ ẩn dụ không còn đúng:**
1. **Không phải câu `BEGIN` là lúc lấy Snapshot:** Ở `REPEATABLE READ`, PostgreSQL chỉ cấp tờ Snapshot lúc bạn thực thi **câu query đầu tiên** (`SELECT`/`INSERT`/`UPDATE`), *không* phải tại thời điểm gõ `BEGIN`!
2. **Ổ đĩa cần dọn rác (`VACUUM`):** Vì ghi bút bi giữ lại cả phiên bản cũ ngay trong trang chính (`heap`), các dòng chết (`dead tuples`) sẽ chất đống làm phình bảng nếu không có `VACUUM` ([DB-09](../09-vacuum-bloat/README.md)) dọn dẹp.

```mermaid
sequenceDiagram
    autonumber
    participant TxRR as Reader (REPEATABLE READ)
    participant TxRC as Reader (READ COMMITTED)
    participant Heap as Heap Page 0 (MVCC Tuples)
    participant W as Writer (XID=736)

    Note over Heap: lp=1: xmin=735, xmax=0, balance=1000
    TxRR->>Heap: SELECT #1 -> Lấy Snapshot (736:736:)
    Heap-->>TxRR: balance=1000
    TxRC->>Heap: SELECT #1 -> Lấy Snapshot (736:736:)
    Heap-->>TxRC: balance=1000

    W->>Heap: UPDATE balance=1500 (CHƯA COMMIT)
    Note over Heap: lp=1 (xmin=735, xmax=736, ctid=(0,2))<br/>lp=2 (xmin=736, xmax=0, balance=1500)

    TxRC->>Heap: SELECT #2 -> Snapshot (736:736:) - XID 736 chưa commit!
    Heap-->>TxRC: balance=1000 (Không bị block!)

    W->>Heap: COMMIT (XID 736 đã commit)
    TxRC->>Heap: SELECT #3 -> LẤY SNAPSHOT MỚI (737:737:)
    Heap-->>TxRC: balance=1500
    TxRR->>Heap: SELECT #2 -> GIỮ SNAPSHOT CŨ (736:736:)
    Heap-->>TxRR: balance=1000
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Tuple versions (`t_xmin`, `t_xmax`, `t_ctid`, `t_infomask`) & Commit Log (`pg_xact`)

Như đã mở đầu ở [DB-01](../01-storage-page-heap-toast/README.md), mỗi phiên bản dòng vật lý trên heap đều mang header 23+ bytes chứa:
- **`t_xmin`:** XID (số nguyên không dấu 32-bit) của transaction tạo ra tuple qua `INSERT` hoặc `UPDATE`.
- **`t_xmax`:** `0` nếu tuple chưa bị xóa/sửa; hoặc chứa XID của transaction thực hiện `DELETE`/`UPDATE` (hoặc tạm giữ khóa dòng `FOR UPDATE`).
- **`t_ctid`:** Địa chỉ `(page, offset)` trỏ tới chính nó (khi còn sống) hoặc trỏ tới **phiên bản kế tiếp** (trong lab: khi XID `736` update `lp=1`, `lp=1` đổi `t_ctid` từ `(0,1)` thành `(0,2)` và `t_xmax=736`, còn `lp=2` mang `t_xmin=736, t_xmax=0`).
- **`t_infomask` (Hint Bits):** Trạng thái `COMMITTED` / `ABORTED` nằm trong nhật ký giao dịch **`pg_xact`** (*clog*). Để lần đọc sau không phải mở `pg_xact` kiểm tra lặp đi lặp lại, reader đầu tiên kiểm tra thấy `t_xmin` đã commit sẽ cập nhật luôn **hint bit** ngay vào `t_infomask` của tuple trên buffer (trong lab: trước writer commit `lp=1` có `infomaskHex=2`, sau khi commit và reader đọc lại, hint bit nhảy lên `102` = bật cờ `HEAP_XMIN_COMMITTED = 0x100`!).
  *(Lưu ý: Một transaction chỉ đọc `SELECT` vẫn **không được cấp phát XID** (`pg_current_xact_id()` chỉ sinh khi có write hoặc khi gọi hàm đó), giúp tiết kiệm XID tránh wraparound).*

---

### 3.2 Snapshot (`xmin:xmax:xip_list`) và Visibility Rules

Trong PostgreSQL, `pg_current_snapshot()` trả về một chuỗi dạng **`xmin:xmax:xip_list`** (ví dụ trong lab là **`736:736:`** rồi **`737:737:`**):
- **`xmin`:** Mọi transaction có XID `< xmin` chắc chắn đã kết thúc trước khi snapshot ra đời.
- **`xmax`:** XID **tiếp theo chưa được cấp phát** tại lúc chụp snapshot (`XID >= xmax` sinh ra *sau* snapshot → hoàn toàn vô hình!).
- **`xip_list` (in-progress):** Danh sách XID nằm giữa `[xmin, xmax)` nhưng đang chạy dở tại đúng khoảnh khắc chụp snapshot → cũng coi như chưa commit (vô hình với snapshot này).

**Quy tắc hiển thị (Visibility Rule rút gọn) với Snapshot `S`:**
1. Kiểm tra `t_xmin`:
   - `t_xmin` phải đã **`COMMIT`** (không phải `ABORT` hay đang chạy, trừ khi chính transaction hiện tại vừa tự ghi ở `command_id < cur_cid`).
   - VÀ `t_xmin < S.xmax` đồng thời `t_xmin ∉ S.xip_list`. Nếu trượt → tuple **vô hình**.
2. Kiểm tra `t_xmax`:
   - Nếu `t_xmax == 0` (hoặc `t_xmax` là `ABORTED` hoặc `t_xmax` chỉ là khóa `HEAP_XMAX_LOCK_ONLY` chứ không xóa): tuple **HIỂN THỊ**!
   - Nếu `t_xmax >= S.xmax` hoặc `t_xmax ∈ S.xip_list` (tức bị sửa *sau* hoặc *bởi transaction đang mở lúc snapshot được chụp*): giao dịch xóa chưa xảy ra trong thế giới của Snapshot `S` → tuple **vẫn HIỂN THỊ**!
   - Ngược lại (`t_xmax` đã commit trước Snapshot `S`): tuple đã chết → **VÔ HÌNH**.

---

### 3.3 Snapshot được lấy lúc nào ở `READ COMMITTED` vs `REPEATABLE READ`? (Câu hỏi sâu #2)

| Mức cô lập | Thời điểm chụp Snapshot | Hệ quả quan sát được trong Lab (`writer` đổi `1000 -> 1500` và `COMMIT`) |
| :--- | :--- | :--- |
| **`READ COMMITTED`** *(mặc định trong PostgreSQL)* | Lấy **snapshot MỚI trước MỖI câu lệnh SQL** bên trong transaction! | Trước commit `balance=1000` (`snap=736:736:`); ngay sau writer commit, câu `SELECT` tiếp theo chụp snapshot mới `737:737:` → thấy ngay **`balance=1500`**. |
| **`REPEATABLE READ`** *(và `SERIALIZABLE`)* | Lấy **1 snapshot DUY NHẤT ở câu query đầu tiên** sau `BEGIN` và giữ nguyên cho đến `COMMIT`/`ROLLBACK`! | Trước commit thấy `balance=1000` (`snap=736:736:`); sau khi writer commit, vẫn dùng `736:736:` → **vẫn thấy `balance=1000` nhất quán đến cuối transaction**! |

*(Chú ý tinh tế: Nếu bạn chạy `BEGIN ISOLATION LEVEL REPEATABLE READ;` nhưng **chưa chạy câu SQL nào**, PG vẫn **chưa chụp snapshot**. Nếu writer commit TRƯỚC câu `SELECT` đầu tiên, reader vẫn thấy giá trị mới `1500`!)*

---

### 3.4 Reader có bao giờ block Writer trong PostgreSQL không? (Câu hỏi sâu #1)

Nguyên tắc vàng của MVCC là: **Readers never block writers, writers never block readers** — đối với mọi thao tác DML thông thường (`SELECT` vs `INSERT`/`UPDATE`/`DELETE`). Nhưng câu trả lời kỹ sư Senior phải chỉ ra **3 ngoại lệ cực kỳ thực tế**:

1. **DDL (`AccessExclusiveLock`) đụng `AccessShareLock` của Reader — ngoại lệ hay gây downtime nhất:**
   - Mọi câu `SELECT` thông thường đều giữ **table-level `AccessShareLock`** tới hết transaction.
   - Lệnh `ALTER TABLE`, `VACUUM FULL`, `DROP TABLE`, `TRUNCATE`, `REINDEX` (non-concurrent) đòi **`AccessExclusiveLock`** — xung đột với `AccessShareLock`!
   - Hệ quả: `SELECT` dài 10 phút **chặn đứng `ALTER TABLE`** (`[4]` trong lab tái hiện bằng `lock_timeout = '80ms'`: `ERROR: canceling statement due to lock timeout`). Nguy hiểm hơn: **mọi `SELECT`/`INSERT`/`UPDATE` mới tới sau `ALTER TABLE` bị xếp hàng chờ phía sau lock queue của `ALTER TABLE`** → sập toàn bộ app!
2. **`SELECT ... FOR UPDATE / FOR SHARE`:** Về bản chất là `SELECT` có xin **row-level lock**, nên khóa cả các transaction ghi hoặc đọc-để-khóa trên cùng dòng đó (học sâu ở [DB-12](../12-row-locks-skip-locked/README.md)).
3. **Reader mở transaction dài ghim `OldestXmin` cản trở `VACUUM` (gián tiếp) & xung đột trên Read Replica:**
   - Không khóa `INSERT`/`UPDATE` ngay lập tức, nhưng chặn `VACUUM` thu hồi dead tuple ([DB-09](../09-vacuum-bloat/README.md)), và trên Streaming Replica có thể gây **replication conflict cancel query** nếu `hot_standby_feedback = off`.

---

### 3.5 So sánh MVCC PostgreSQL vs Undo Log (MySQL InnoDB / Oracle)

| Tiêu chí | PostgreSQL (In-Heap Tuple Versioning) | MySQL InnoDB / Oracle (In-Place + Undo / Rollback Segment) |
| :--- | :--- | :--- |
| **Vị trí bản mới** | Ghi thêm tuple version mới ngay trên heap page (trỏ `ctid` cũ → mới). | Ghi đè trực tiếp dữ liệu mới lên clustered/heap page, đẩy **bản cũ sang Undo Log**. |
| **`ROLLBACK` một batch 1 triệu dòng** | **Tức thì $O(1)$!** Chỉ đánh dấu `XID = ABORTED` trong `pg_xact`, không phải hoàn tác từng dòng (nhưng để lại rác cho `VACUUM` dọn). | **Chậm $O(N)$!** Phải đọc ngược Undo Log hoàn tác lại từng trang dữ liệu đã sửa. |
| **Tác động đọc dữ liệu cũ** | Tốn heap bloat & đọc qua version chuỗi nếu bảng ít được `VACUUM`. | Bảng chính luôn gọn, nhưng reader lâu phải lội Undo Log chain dài (`snapshot too old` ở Oracle / history list length tăng ở MySQL). |
| **Cơ chế dọn dẹp** | `VACUUM` / `autovacuum` dọn dead tuples & index pointers ([DB-09](../09-vacuum-bloat/README.md)). | Purge thread dọn Undo Log khi không còn read view nào cần. |
| **Cập nhật Secondary Index** | Mọi `UPDATE` **non-HOT** đều phải chèn pointer mới vào **tất cả các index** của bảng ([DB-01](../01-storage-page-heap-toast/README.md)). | InnoDB không cần đụng secondary index nếu cột indexed không đổi (vì secondary trỏ tới PK cố định!). |

---

## 4. Code minh họa

### 4.1 Quan sát `xmin`, `xmax`, `snapshot` và `AccessShareLock` trong Java 21

Trích từ [`MvccLabRunner.java`](./lab/src/main/java/com/lab/db/MvccLabRunner.java):

```java
// Trích MvccLabRunner.java — 2 reader song song với 1 writer đang update chưa commit
readerRr.setAutoCommit(false);
readerRr.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
int rrBefore = MvccSnapshotLab.readBalance(readerRr); // Snapshot được chốt NGAY tại đây (736:736:)

readerRc.setAutoCommit(false);
readerRc.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
int rcBefore = MvccSnapshotLab.readBalance(readerRc);

writer.setAutoCommit(false);
writer.createStatement().executeUpdate("UPDATE mvcc_accounts SET balance = 1500 WHERE id = 1");
// Heap page 0 hiện có 2 phiên bản vật lý: lp=1 (xmax=736, ctid=(0,2)) và lp=2 (xmin=736)!
// Cả readerRr lẫn readerRc đều đọc ngay 1000 mà KHÔNG BỊ BLOCK!

writer.commit();
// readerRc đọc lần tiếp theo -> lấy snapshot mới (737:737:) -> thấy 1500
// readerRr đọc lần tiếp theo -> giữ snapshot cũ (736:736:) -> vẫn thấy 1000!
```

**Sai vs Đúng khi chạy DDL trên bảng có Reader đang hoạt động:**

```sql
-- ❌ SAI: Chạy DDL không đặt lock_timeout -> treo chờ SELECT chạy báo cáo và làm hàng đợi toàn app tắc theo!
ALTER TABLE mvcc_accounts ADD COLUMN note TEXT;

-- ✅ ĐÚNG: Luôn đặt lock_timeout ngắn + vòng retry khi migrate schema online
SET LOCAL lock_timeout = '2s';
ALTER TABLE mvcc_accounts ADD COLUMN note TEXT;
```

### 4.2 Legacy corner (Java 7 / JBoss / JDBC & Oracle/DB2)

- **Code JDBC cũ tắt `autoCommit = false` để "tối ưu batch read" nhưng quên `commit()`/`close()`:** Nhiều service Java 7 + JDBC/JBoss giữ transaction read-only mở suốt quá trình gọi HTTP ra hệ thống đối tác hoặc quên đóng ResultSet/Connection trước khi trả về pool (hoặc cấu hình pool không auto-rollback). Trên PostgreSQL, giao dịch đang mở dưới `REPEATABLE READ` (hoặc đang giữ snapshot dở) vừa ghim `OldestXmin` chặn `VACUUM`, vừa giữ `AccessShareLock` chặn mọi bước migration CI/CD triển khai ngoài giờ cao điểm!
- **Khác biệt `READ COMMITTED` vs DB2/Oracle:** Dù đều có tên `READ COMMITTED`, nhưng trên **DB2 (z/OS hoặc LUW mặc định `CS` - Cursor Stability cũ không bật `cur_commit`)**, reader thực sự **có thể bị writer khóa** khi đọc dòng đang được update chưa commit! Khi chuyển sang PostgreSQL, MVCC triệt tiêu hoàn toàn blocking ở DML đọc-ghi đó.

---

## 5. Quan sát & đo đạc

```powershell
# PowerShell — tại thư mục lab/
mvn -o -B verify exec:java
java .\solutions\MvccVisibilityDecoder.java
```

**Output thực đo ghi nhận từ `MvccLabRunner` (PostgreSQL 14.15):**

```text
[1] Initial tuple: [HeapTupleVersion[lp=1, tXmin=735, tXmax=0, tCtid=(0,1), infomaskHex=802]]
[2] While Writer (xid=736) is UNCOMMITTED:
  Physical tuples: [HeapTupleVersion[lp=1, tXmin=735, tXmax=736, tCtid=(0,2), infomaskHex=2],
                    HeapTupleVersion[lp=2, tXmin=736, tXmax=0, tCtid=(0,2), infomaskHex=2802]]
  READ COMMITTED reader still sees balance=1000 (NO blocking!)
  REPEATABLE READ reader sees balance=1000 (snap=736:736:)

[3] After Writer COMMITS:
  READ COMMITTED reader takes NEW snapshot (736:736: -> 737:737:) -> balance=1500
  REPEATABLE READ reader keeps FIRST snapshot (736:736:) -> balance=1000
  Physical tuples post-commit: [HeapTupleVersion[lp=1, tXmin=735, tXmax=736, tCtid=(0,2), infomaskHex=102],
                                HeapTupleVersion[lp=2, tXmin=736, tXmax=0, tCtid=(0,2), infomaskHex=2802]]

[4] Reader holding AccessShareLock blocked ALTER TABLE writer:
  ERROR: canceling statement due to lock timeout
```

**Giải mã hex `infomaskHex` quan sát được:**
- `0x802` ban đầu: `0x0800` (`HEAP_XMAX_INVALID`) + `0x0002` (`HEAP_HASVARWIDTH`).
- `0x2` khi `lp=1` bị lock/update: `0x0800` bị gỡ (giờ `t_xmax=736` hợp lệ!) + `t_xmin=735` chưa kịp bật hint bit hoặc vừa reset.
- `0x102` sau khi commit & đọc lại: `0x0100` (`HEAP_XMIN_COMMITTED`) được set làm hint bit!
- `0x2802` ở `lp=2`: `0x2000` (`HEAP_UPDATED`) + `0x0800` (`HEAP_XMAX_INVALID`) + `0x0002`.

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn / Snapshot | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| **`READ COMMITTED`** (mặc định) | Snapshot rất ngắn (từng statement), không giữ `BackendXmin` lâu, gần như không gặp `40001`. | Hai lần đọc trong cùng 1 transaction có thể thấy số liệu khác nhau (**Non-Repeatable / Phantom Read**). | Hầu hết các API OLTP đơn giản (mỗi request chỉ gồm 1 query chính hoặc dùng row locking `FOR UPDATE` / atomic `UPDATE`). |
| **`REPEATABLE READ`** | Toàn bộ các `SELECT` trong cùng transaction nhìn 1 thế giới nhất quán bất biến. | Giữ transaction snapshot dài ghim `OldestXmin`; hai writer chạm 1 dòng bị lỗi **`40001`** buộc app phải có cơ chế retry. | Xuất báo cáo tài chính nhiều câu `SELECT` nối tiếp, `pg_dump --single-transaction`. |
| **PG In-Heap MVCC** (tổng thể PG) | `ROLLBACK` nhanh $O(1)$; đọc cực sạch không bao giờ nghẽn DML. | Bắt buộc vận hành tốt `autovacuum` để dọn dead tuple và tránh bloat ([DB-09](../09-vacuum-bloat/README.md)). | Workload đọc/ghi song song cao; hạn chế update vô ích toàn bảng khi không đổi giá trị. |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **`ALTER TABLE ADD COLUMN` nhỏ gây sập toàn bộ production web server (Lock Queue Amplification)** — *Triệu chứng:* Chạy 1 DDL tức thời mà treo, vài giây sau toàn bộ pool HikariCP cạn kết nối vì mọi query `SELECT`/`UPDATE` bị treo `waiting`! *Nguyên nhân:* Một reader (`SELECT` báo cáo dài hoặc `idle in transaction`) giữ `AccessShareLock`; `ALTER TABLE` đòi `AccessExclusiveLock` phải xếp hàng chờ reader kia xong, **và mọi request `SELECT` mới tới sau đều phải xếp hàng sau `ALTER TABLE`**. *Cách tránh:* Luôn đặt `SET LOCAL lock_timeout = '2s'` + retry backoff cho mọi script migration DDL.
2. **Hiểu sai thời điểm Snapshot của `REPEATABLE READ` (gọi `BEGIN`, chờ bên ngoài rồi mới `SELECT`)** — *Triệu chứng:* Mở transaction `REPEATABLE READ` trước khi gọi webhook/tính toán 5 giây rồi mới chạy `SELECT` đầu tiên, kỳ vọng snapshot ở lúc `BEGIN` nhưng lại thấy dữ liệu vừa được commit ở giây thứ 3! *Nguyên nhân:* PG trì hoãn tạo snapshot tới **câu lệnh truy vấn đầu tiên**, không phải lúc `BEGIN`. *Cách tránh:* Nếu bắt buộc chốt mốc snapshot tại thời điểm A, hãy gọi một câu `SELECT 1;` (hoặc truy vấn bất kỳ) ngay sau `BEGIN`.
3. **Update "no-op" (cập nhật giá trị y hệt cũ) vẫn đẻ tuple mới & dead tuple MVCC** — *Triệu chứng:* ORM (Hibernate/JPA cũ) tự động sinh `UPDATE table SET col1=?, col2=?, ...` trên tất cả các dòng mỗi lần save dù giá trị không đổi → WAL phình to, dead tuple tăng vọt, MVCC tạo version chuỗi thừa. *Nguyên nhân:* PG không bỏ qua `UPDATE` trùng giá trị trừ khi có trigger `suppress_redundant_updates_trigger()`. *Cách tránh:* Chỉ `UPDATE` khi dữ liệu thay đổi (`WHERE col IS DISTINCT FROM ...` hoặc `dynamicUpdate`).

---

## 8. Liên hệ thực tế công việc

Ngay tuần này trên hệ thống của bạn:
- Soi các transaction đang ghim `backend_xmin` quá lâu bằng câu lệnh:
  ```sql
  SELECT pid, state, backend_xid, backend_xmin, now() - xact_start AS tx_age, left(query, 80)
  FROM pg_stat_activity
  WHERE backend_xmin IS NOT NULL
  ORDER BY age(backend_xmin) DESC;
  ```
- Quy ước bắt buộc trong mọi PR migration SQL ở công ty: **không một file Flyway/Liquibase DDL nào được chạy trực tiếp trên bảng có traffic mà thiếu `SET lock_timeout = '2000ms';`**.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Không có đáp án ở đây; đáp án nằm trong [solutions.md](./solutions.md).)

1. Giải thích vai trò của **`t_xmin`**, **`t_xmax`**, **`t_ctid`**, và **hint bit (`t_infomask`)** khi một dòng bị `UPDATE` nhưng chưa `COMMIT`, và sau khi đã `COMMIT`.
2. Đọc chuỗi snapshot `736:740:736,738` — từng con số có ý nghĩa gì? Với tuple mang `t_xmin=738, t_xmax=0` (và `738` đã commit ngay sau lúc snapshot được chụp), tuple đó có hiển thị với snapshot này không?
3. **Snapshot được chụp vào lúc nào** ở `READ COMMITTED` vs `REPEATABLE READ`? Nêu bẫy xảy ra nếu viết `BEGIN ISOLATION LEVEL REPEATABLE READ` xong làm việc khác 5 giây mới chạy `SELECT` đầu tiên.
4. **Reader có bao giờ block Writer trong PostgreSQL không?** Giải thích câu trả lời chuẩn cả trường hợp DML bình thường lẫn ngoại lệ DDL gây lock queue.
5. So sánh sự khác nhau cốt lõi về lưu trữ vật lý và độ trễ `ROLLBACK` giữa **MVCC PostgreSQL** và **Undo Log (MySQL InnoDB / Oracle)**.

---

## 10. Cheatsheet 1 trang

- **In-Heap Tuple Header:** `t_xmin` (người tạo), `t_xmax` (người xóa/update, `0` nếu còn sống), `t_ctid` (trỏ phiên bản kế tiếp), `t_infomask` (hint bit `HEAP_XMIN_COMMITTED`, v.v.).
- **Snapshot `xmin:xmax:xip_list`:**
  - `tx < xmin`: đã hoàn tất trước snapshot.
  - `tx >= xmax` hoặc `tx ∈ xip_list`: **vô hình** với snapshot.
- **Thời điểm lấy Snapshot:**
  - `READ COMMITTED` → trước **mỗi statement**.
  - `REPEATABLE READ` / `SERIALIZABLE` → tại **statement đầu tiên** (không phải lúc `BEGIN`).
- **Blocking Rule:**
  - DML `SELECT` ↔ DML `INSERT/UPDATE/DELETE`: **không bao giờ block nhau**.
  - DML `SELECT` (`AccessShareLock`) ↔ DDL `ALTER TABLE` (`AccessExclusiveLock`): **BLOCK nhau & kéo tắc queue** → luôn đặt `lock_timeout`!

---

## 11. Tài liệu tham khảo

- [PostgreSQL Documentation — Concurrency Control (MVCC & Isolation)](https://www.postgresql.org/docs/current/mvcc-intro.html) — giới thiệu cơ chế không lock đọc/ghi và Snapshot.
- [PostgreSQL Documentation — Database Page Layout & Tuple Header](https://www.postgresql.org/docs/current/storage-page-layout.html) — đặc tả `t_xmin`, `t_xmax`, `t_ctid`, `t_infomask`.
- [PostgreSQL Documentation — Explicit Locking & Lock Conflicts Matrix](https://www.postgresql.org/docs/current/explicit-locking.html) — ma trận xung đột `AccessShareLock` vs `AccessExclusiveLock`.
- [The Internals of PostgreSQL — Chapter 5: Concurrency Control (interdb.jp)](https://www.interdb.jp/pg/pgsql05.html) — trình bày cực sâu thuật toán visibility check, `pg_xact`, và hint bits.
- Alex Petrov, *Database Internals* (O'Reilly) — Chương 5: Concurrency Control & MVCC vs Undo logs.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
