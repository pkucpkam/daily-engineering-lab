---
id: DB-10
title: "Isolation levels & anomalies"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-09]
related_lessons: []
related_existing: [01-software-engineering/notes/phantom-read.md, 01-software-engineering/notes/transaction-boundary.md]
last_updated: 2026-11-28
---

# DB-10 · Isolation levels & anomalies

> **TL;DR** — Chuẩn ANSI SQL-92 chỉ là bản đặc tả tối thiểu: trên thực tế **PostgreSQL loại bỏ hoàn toàn Dirty Read** (ngay cả khi chọn `READ UNCOMMITTED`, PG tự nâng lên `READ COMMITTED`), và **PostgreSQL `REPEATABLE READ` thực chất là Snapshot Isolation nên CHẶN LUÔN cả Phantom Read** (mạnh hơn chuẩn SQL!). Tuy nhiên **`READ COMMITTED` mặc định KHÔNG ngăn nổi Lost Update** nếu code Java dùng pattern *Read → tính ở App → Write* (`1000 + 100` và `+ 200` ra `1200` thay vì `1300`!). Muốn an toàn: hoặc nâng lên **`REPEATABLE READ` (và retry `SQLSTATE 40001`)**, hoặc giữ `READ COMMITTED` kèm **`SELECT ... FOR UPDATE` / Optimistic `WHERE version = ?` / Atomic SQL update (`SET bal = bal + 200`)**.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-09](../09-vacuum-bloat/README.md) |
| **Đã có trong repo** | [phantom-read.md](../../notes/phantom-read.md)<br>[transaction-boundary.md](../../notes/transaction-boundary.md) — link tới, không viết lại |

**Phạm vi bắt buộc**
- dirty/non-repeatable/phantom read
- lost update
- isolation levels chuẩn SQL vs thực tế PG
- READ COMMITTED mặc định

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- READ COMMITTED có ngăn lost update không?
- REPEATABLE READ của PG khác chuẩn SQL ở đâu?

**Ý tưởng lab / demo**
- Script tái hiện từng anomaly với 2 session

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

Trong hệ thống tài chính/đơn hàng dùng PostgreSQL mặc định (`READ COMMITTED`):
1. Hai request đồng thời nạp `+100` và `+200` vào một tài khoản có sẵn `1,000` thông qua code Java *đọc số dư → cộng trong Java → `UPDATE SET balance = ?`*. Không hề có bất kỳ lỗi hay exception nào được log ra, nhưng cuối ngày kiểm kê **số dư chỉ còn `1,200` — mất oan `100` (Lost Update)**!
2. Nhiều kỹ sư đọc bảng chuẩn ANSI SQL-92 rồi nghĩ *"PostgreSQL `REPEATABLE READ` vẫn bị Phantom Read giống chuẩn SQL nên phải nhảy lên `SERIALIZABLE` hoặc `LOCK TABLE` mới đếm đúng!"* — dẫn đến lock thừa hoặc hiểu sai bản chất lỗi **`40001` (`could not serialize access due to concurrent update`)**.

Nếu bạn chưa đọc qua 2 ghi chú nền tảng trong repo về định nghĩa đọc bóng ma và ranh giới giao dịch, hãy xem kèm [phantom-read.md](../../notes/phantom-read.md) và [transaction-boundary.md](../../notes/transaction-boundary.md) trước khi đi sâu vào cơ chế đặc thù của PostgreSQL ở bên dưới.

---

## 2. Mô hình tư duy (mental model)

Hãy xem **Isolation Level** như mức độ **"đóng băng thế giới"** cấp cho một transaction đang chạy:
- **`READ COMMITTED` (mặc định):** Mỗi câu lệnh SQL đứng riêng lẻ giống một bức ảnh chụp nhanh tại thời điểm bắt đầu câu đó. Hai câu `SELECT` trong cùng một transaction nhìn thấy **2 bức ảnh khác nhau** nếu ở giữa có ai đó `COMMIT`.
- **`REPEATABLE READ` (Snapshot Isolation trong PG):** Cả transaction chia sẻ chung **1 bức ảnh duy nhất** từ lúc chạy query đầu tiên ([DB-08](../08-mvcc/README.md)). Không ai chen ngang sửa hay thêm dòng lọt vào ảnh của bạn được (**chặn cả Phantom Read!**) — nhưng nếu bạn sửa cùng một dòng với người khác đã commit sau lúc chụp ảnh, PG chặn bằng luật *First-Committer-Wins* (`40001`).

**Chỗ ẩn dụ không còn đúng:**
1. **`REPEATABLE READ` KHÔNG chống được mọi anomaly:** Dù chặn sạch Dirty Read, Non-Repeatable Read, Phantom Read và Lost Update cùng 1 dòng, nó vẫn có kẽ hở **Write Skew** khi 2 transaction đọc chung điều kiện nhưng **sửa 2 dòng khác nhau** (học sâu ở [DB-11](../11-write-skew-serializable/README.md))!
2. **`UPDATE ... SET amount = amount + 200` hành xử KHÁC hẳn read-modify-write trong Java:** Khi chạy `UPDATE` nguyên tử dưới `READ COMMITTED`, PG không mù quáng dùng giá trị ảnh cũ để cộng — nó chờ row lock xong sẽ dùng **EvalPlanQual (`EPQ`)** đọc lại phiên bản mới nhất vừa commit của dòng đó rồi mới cộng!

```mermaid
sequenceDiagram
    autonumber
    participant Tx1 as Tx1 (+100)
    participant DB as PostgreSQL (id=1, amount=1000)
    participant Tx2 as Tx2 (+200)

    rect rgb(255, 235, 235)
        Note over Tx1,Tx2: Pattern SAI: App Read-Modify-Write dưới READ COMMITTED -> LOST UPDATE!
        Tx1->>DB: SELECT amount -> 1000
        Tx2->>DB: SELECT amount -> 1000
        Tx1->>DB: UPDATE SET amount = 1100#59; COMMIT
        Tx2->>DB: UPDATE SET amount = 1200#59; COMMIT
        Note over DB: Kết quả = 1200 (Mất +100 của Tx1!)
    end

    rect rgb(235, 250, 235)
        Note over Tx1,Tx2: Pattern ĐÚNG: REPEATABLE READ (First-Committer-Wins)
        Tx1->>DB: UPDATE SET amount = 1100#59; COMMIT
        Tx2->>DB: UPDATE SET amount = 1200 (chạm dòng đã đổi sau snapshot!)
        DB-->>Tx2: ERROR SQLSTATE 40001 (could not serialize access) -> App retry!
    end
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Ma trận Chuẩn ANSI SQL-92 vs Thực tế PostgreSQL (Câu hỏi sâu #2)

Đây là chỗ rất hay bị hỏi phỏng vấn và là câu trả lời cho câu hỏi sâu **"`REPEATABLE READ` của PG khác chuẩn SQL ở đâu?"**:

| Isolation Level | Dirty Read | Non-Repeatable Read | Phantom Read | Lost Update *(cùng 1 dòng)* | Write Skew *(2 dòng khác nhau)* |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **SQL-92 `READ UNCOMMITTED`** | Có thể | Có thể | Có thể | Có thể | Có thể |
| **PG `READ UNCOMMITTED`** *(map → `READ COMMITTED`)* | **Không bao giờ** | Có thể | Có thể | Có *(với RMW ở app)* | Có thể |
| **SQL-92 `READ COMMITTED`** | Không | Có thể | Có thể | Có thể | Có thể |
| **PG `READ COMMITTED` (mặc định)** | **Không** | **Có thể** *(1000→2000)* | **Có thể** *(3→4)* | **Có với RMW app / Không với atomic SQL (EPQ)** | Có thể |
| **SQL-92 `REPEATABLE READ`** | Không | Không | **Có thể** *(chuẩn SQL cho phép Phantom!)* | Không nói rõ trong SQL-92 | Có thể |
| **PG `REPEATABLE READ`** *(Snapshot Isolation)* | **Không** | **Không** | **KHÔNG (PG chặn triệt để!)** | **KHÔNG (`SQLSTATE 40001`)** | **Vẫn có thể!** |
| **PG `SERIALIZABLE`** *(SSI - DB-11)* | **Không** | **Không** | **KHÔNG** | **KHÔNG (`40001`)** | **KHÔNG (`40001`)** |

**Tóm tắt 3 điểm khác biệt cốt lõi của PostgreSQL `REPEATABLE READ` so với chuẩn ANSI SQL:**
1. **Chặn luôn Phantom Read:** Theo chuẩn SQL-92, mức `REPEATABLE READ` chỉ bắt buộc chặn Dirty & Non-Repeatable Read và *cho phép* Phantom Read. Nhưng vì PostgreSQL triển khai `REPEATABLE READ` bằng **Snapshot Isolation (SI)** đọc nhất quán trên đúng 1 MVCC snapshot cho toàn transaction (kể cả range query `WHERE status = 'PENDING'`), nên **Phantom Read hoàn toàn KHÔNG xảy ra trong PG `REPEATABLE READ`** (trong lab `[2b]`: `firstCount=3 -> secondCount=3`, không bị lọt bản ghi `5` vừa commit!).
2. **Bắt buộc cơ chế retry khi gặp `SQLSTATE 40001`:** Vì không dùng Two-Phase Locking nặng nề mà dùng **First-Committer-Wins**, hai giao dịch `REPEATABLE READ` cùng sửa 1 dòng sẽ làm giao dịch đến sau bị abort với `ERROR: could not serialize access due to concurrent update` (**`40001`**). Chuẩn SQL chỉ nói "đảm bảo anomaly không xảy ra" nhưng không áp đặt hình thức lock vs abort.
3. **PG loại bỏ hoàn toàn `READ UNCOMMITTED`:** Có gọi `SET TRANSACTION ISOLATION LEVEL READ UNCOMMITTED` thì PG vẫn chạy ở `READ COMMITTED` — bạn **không bao giờ đọc phải dữ liệu chưa commit** trong PostgreSQL (`[1]` trong lab: `observed=1000`).

---

### 3.2 `READ COMMITTED` mặc định & câu hỏi: "`READ COMMITTED` có ngăn Lost Update không?" (Câu hỏi sâu #1)

Câu trả lời chính xác nhất phải tách rõ **2 cách viết code**:

1. **Với mô hình Read-Modify-Write ở tầng Application (Hibernate entity load → tính ở Java → save lại):**
   - **KHÔNG!** `READ COMMITTED` **KHÔNG ngăn được Lost Update**.
   - Lý do bên dưới: Câu `SELECT amount FROM iso_contracts WHERE id = 1` lấy snapshot tại `T1` (`1000`) và **chỉ giữ `AccessShareLock` (KHÔNG khóa dòng)**. Cả Tx1 và Tx2 cùng đọc `1000`, đều tính ở RAM Java (`1100` và `1200`). Khi Tx1 ghi `1100` và `COMMIT`, row lock được thả ra. Tx2 thực thi câu `UPDATE iso_contracts SET amount = 1200 WHERE id = 1` — nó **mù hoàn toàn về việc `1000` đã thành `1100`**, ghi đè thẳng `1200` → **mất `+100` trong im lặng** (lab `[3a]`: `finalAmount=1200, tx2SqlState=OK`!).
2. **Với Atomic single-statement `UPDATE ... SET amount = amount + 200 WHERE id = 1` (hoặc `SELECT ... FOR UPDATE`):**
   - **CÓ, PostgreSQL tự ngăn Lost Update cho đúng trường hợp này bằng row lock + `EvalPlanQual` (`EPQ`)!**
   - Cơ chế bên trong: Khi Tx2 chạy `UPDATE ... SET amount = amount + 200 WHERE id = 1` lúc Tx1 đang giữ row lock chưa commit, Tx2 **bị block chờ** trên `transactionid` của Tx1. Ngay khi Tx1 `COMMIT` (`1100`), Tx2 tỉnh dậy; vì đây là câu `UPDATE` dưới `READ COMMITTED` và thấy dòng vừa thay đổi (`t_xmax` của bản `1000` là Tx1 đã commit!), PG kích hoạt **`EvalPlanQual` (EPQ)**: **lấy bản ghi `1100` mới commit làm đầu vào (và kiểm tra lại điều kiện `WHERE`)** rồi mới tính `1100 + 200 = 1300`! (Xem kết quả lab `[3d]`: **`finalAmount=1300`**!).
   - *(Cảnh báo EPQ cực quan trọng: Nếu điều kiện `WHERE` trong câu `UPDATE` đó không còn khớp với phiên bản `1100` mới nữa — VD `WHERE status = 'PENDING'` mà Tx1 vừa đổi thành `'APPROVED'` — `EPQ` sẽ **bỏ qua không update dòng đó (`0` rows affected)**! Và lưu ý `EPQ` dùng snapshot của bản mới chỉ cho dòng đang sửa, không chụp lại toàn bộ subqueries trong câu SQL.)*

---

## 4. Code minh họa

### 4.1 Tái hiện Lost Update (`READ COMMITTED`) vs First-Committer-Wins (`REPEATABLE READ`) vs `FOR UPDATE` / Atomic SQL

Chi tiết đầy đủ nằm ở [`IsolationAnomaliesLab.java`](./lab/src/main/java/com/lab/db/IsolationAnomaliesLab.java) và [`IsolationLabRunner.java`](./lab/src/main/java/com/lab/db/IsolationLabRunner.java). Dưới đây là mẫu sửa đúng lỗi Read-Modify-Write trong Java + JDBC (đối chiếu thêm với decision guide tại [pessimistic-vs-optimistic-lock.md](../../concept-decisions/pessimistic-vs-optimistic-lock.md)):

```java
// ❌ SAI: Read-Modify-Write dưới READ COMMITTED (mặc định PG / JDBC) -> mất tiền im lặng!
int bal = queryInt(conn, "SELECT amount FROM iso_contracts WHERE id = 1"); // 1000
// thread khác vừa commit 1100 ở giữa khoảng thời gian này!
updateRowAmount(conn, bal + 200); // ghi đè 1200 -> MẤT 100!

// ✅ ĐÚNG 1 (Pessimistic): Khóa dòng ngay lúc đọc (xem sâu ở DB-12)
int balLocked = queryInt(conn, "SELECT amount FROM iso_contracts WHERE id = 1 FOR UPDATE");
updateRowAmount(conn, balLocked + 200);

// ✅ ĐÚNG 2 (Optimistic Locking): Dùng cột version, kiểm tra updateCount == 1
// UPDATE iso_contracts SET amount = ?, version = version + 1 WHERE id = 1 AND version = ?;

// ✅ ĐÚNG 3 (Atomic SQL): Đẩy phép cộng xuống DB để EvalPlanQual xử lý trực tiếp
// UPDATE iso_contracts SET amount = amount + 200 WHERE id = 1;

// ✅ ĐÚNG 4 (REPEATABLE READ + Retry loop): Bắt SQLException có getSQLState().equals("40001") để rollback & retry!
```

### 4.2 Legacy corner (Java 7 / JBoss / JDBC & eBAF / DB2)

- **Bẫy `@Transactional` & Spring/EJB Retry trong hệ thống legacy:** Như đã phân tích kỹ trong [transaction-boundary.md](../../notes/transaction-boundary.md), không bao giờ `try/catch` nuốt `SQLException` (`SQLSTATE 40001` hay `-803`) bên trong lớp DAO rồi cố `commit()` tiếp — trên PG, giao dịch bị lỗi serialization **`40001`** (hay bất kỳ lỗi SQL nào!) sẽ làm **cả transaction PG rơi vào trạng thái `aborted` (`25P02: current transaction is aborted`)**! Mọi vòng retry khi dùng `REPEATABLE READ` / `SERIALIZABLE` bắt buộc phải **nằm NGOÀI ranh giới transaction** (`ROLLBACK` sạch connection trước rồi mở transaction mới thử lại!).
- **Khác biệt mặc định giữa MySQL InnoDB và PostgreSQL / DB2 / Oracle:** Khi chuyển một app Java từ MySQL InnoDB (mặc định là `REPEATABLE READ`) sang PostgreSQL (mặc định là **`READ COMMITTED`**), các đoạn code vốn vô tình dựa vào tính chất "đọc đi đọc lại trong cùng `@Transactional` không đổi" sẽ bắt đầu gặp **Non-Repeatable Read** và **Phantom Read** (cũng như mất cảnh báo `40001` khi 2 người cùng sửa 1 dòng → chuyển thẳng thành **Lost Update** im lặng!).

---

## 5. Quan sát & đo đạc

```powershell
# PowerShell — tại thư mục lab/
mvn -o -B verify exec:java
java .\solutions\IsolationPatternFixes.java
```

**Output thực đo ghi nhận từ `IsolationLabRunner` (PostgreSQL 14.15, 2 threads đồng thời):**

```text
[1] Dirty Read under READ_UNCOMMITTED (expected 1000, PG upgrades to RC): observed=1000
[2a] READ COMMITTED  : ReadPhenomenaResult[firstRead=1000, secondRead=2000, firstCount=3, secondCount=4] (Non-repeatable & Phantom occur!)
[2b] REPEATABLE READ : ReadPhenomenaResult[firstRead=1000, secondRead=1000, firstCount=3, secondCount=3] (PG Snapshot Isolation blocks BOTH!)
[3a] RMW READ COMMITTED              : LostUpdateResult[finalAmount=1200, tx2SqlState=OK] (+100 LOST, expected 1300!)
ERROR:  could not serialize access due to concurrent update
[3b] RMW REPEATABLE READ (First-Committer-Wins): LostUpdateResult[finalAmount=1100, tx2SqlState=40001] (SQLSTATE 40001 prevents corruption!)
[3c] RMW READ COMMITTED + FOR UPDATE : LostUpdateResult[finalAmount=1300, tx2SqlState=OK] (final=1300, lossless!)
[3d] Atomic SQL UPDATE under RC (EPQ): finalAmount=1300 (final=1300, lossless!)
```

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Cơ chế chống xung đột | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| **`READ COMMITTED` + Atomic `UPDATE`** | Không tốn round-trip lock trước; tận dụng **EPQ** của PG rất nhanh; không sinh `40001`. | Chỉ dùng được khi toàn bộ logic tính toán diễn đạt gọn trong 1 câu `UPDATE ... SET x = x + ? WHERE ...`. | Tăng/giảm tồn kho, trừ số dư đơn giản, bộ đếm (`WHERE amount >= ?`). |
| **`READ COMMITTED` + `SELECT ... FOR UPDATE`** | Dễ hiểu; chạy đủ logic Java phức tạp trước khi ghi; ngăn hoàn toàn Lost Update. | Gây chờ lock (giảm throughput khi 1 dòng cực nóng + nguy cơ deadlock nếu khóa nhiều dòng lệch thứ tự). | Nghiệp vụ tài chính cần kiểm tra nhiều bảng trước khi ghi (hoàn tất lock dưới vài ms). |
| **`READ COMMITTED` + Optimistic `version`** | Zero DB lock trong lúc xử lý Java; rất an toàn kể cả qua nhiều HTTP request (màn hình edit form). | Tỷ lệ xung đột cao làm người dùng / app phải retry nhiều (`updateCount == 0`). | Form người dùng sửa đổi, tranh chấp vừa/thấp, microservices không muốn giữ DB tx lâu. |
| **`REPEATABLE READ` + App Retry (`40001`)** | Tự động chống Non-Repeatable, Phantom Read **và** Lost Update mà không cần `FOR UPDATE`. | Bắt buộc viết **retry loop ngoài transaction** cho lỗi `40001`; **vẫn bị Write Skew** (chuyển lên `SERIALIZABLE` ở [DB-11](../11-write-skew-serializable/README.md) nếu cần!). | Báo cáo đa query, logic nghiệp vụ tổng hợp trên 1 thực thể có retry idempotent. |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Dùng JPA/Hibernate load Entity ở `READ COMMITTED` mà quên `@Version` (`OptimisticLock`)** — *Triệu chứng:* Hai API/worker cùng gọi `order.setAmount(...)` + `save()` dưới mặc định `READ COMMITTED` → không báo bất kỳ exception nào, dữ liệu của worker chậm hơn âm thầm ghi đè sạch dữ liệu worker trước! *Nguyên nhân:* JPA sinh `UPDATE table SET col1=?, col2=?, ... WHERE id=?` không kiểm tra trạng thái cũ — đúng mô hình Read-Modify-Write `1200` đè `1100` trong lab `[3a]`. *Cách tránh:* Luôn gắn `@Version` (Optimistic Lock) hoặc dùng `SELECT ... FOR UPDATE` / query `UPDATE` nguyên tử kèm điều kiện trạng thái.
2. **Bật `REPEATABLE READ` trên Spring `@Transactional` nhưng KHÔNG cài cơ chế Retry cho `SQLSTATE 40001`** — *Triệu chứng:* Vài phần trăm request đồng thời nổ lỗi HTTP 500 `PSQLException: ERROR: could not serialize access due to concurrent update` trên production! *Nguyên nhân:* `REPEATABLE READ` trong PostgreSQL dùng *First-Committer-Wins* lạc quan, nó **cố tình hủy transaction thứ 2** bằng mã `40001` chứ không chờ lock như MySQL `FOR UPDATE`! *Cách tránh:* Bất kỳ service nào dùng `Isolation.REPEATABLE_READ` hoặc `SERIALIZABLE` mà có lệnh ghi bắt buộc phải bọc retry (Spring `@Retryable` đặt *bên ngoài* `@Transactional`) cho `40001`.
3. **Tin vào `READ COMMITTED` + `UPDATE` có kèm subquery `WHERE` phức tạp mà quên cơ chế `EPQ`** — *Triệu chứng:* Câu `UPDATE orders SET status='ASSIGNED' WHERE id = (SELECT id FROM orders ... LIMIT 1)` khi chạy song song bị gán đúp hoặc bỏ sót 0 dòng dù không báo lỗi! *Nguyên nhân:* Dưới `READ COMMITTED`, `EPQ` chỉ re-evaluate phần cột của bảng đang update (`orders`), còn kết quả `SubPlan` (`SELECT id ...`) đã chốt trước khi khóa dòng có thể vẫn chứa ID vừa bị đổi bởi transaction khác! *Cách tránh:* Dùng **`FOR UPDATE SKIP LOCKED`** cho hàng đợi/phân việc ([DB-12](../12-row-locks-skip-locked/README.md)).

---

## 8. Liên hệ thực tế công việc

Việc cụ thể làm ngay tuần này trên codebase Java / JBoss của bạn:
- Tìm kiếm toàn bộ các hàm `selectById(...)` nối tiếp ngay bởi `update(...)` trong Service/DAO layer: kiểm tra xem câu `UPDATE` có đang thiếu `AND version = ?` hoặc `SELECT ... FOR UPDATE` hay không! Với mọi màn hình chỉnh sửa hồ sơ/thanh toán nhiều người dùng cùng mở, chuyển sang **Optimistic Lock (`version`)** hoặc **Atomic SQL `SET col = col + ?`** là cách sửa gọn nhất mà không cần đổi isolation level toàn pool.
- Kiểm tra `defaultTransactionIsolation` của Datasource trong JBoss / HikariCP để biết chính xác app đang chạy ở mức nào (`READ_COMMITTED` hay ai đó đã từng đổi lên `REPEATABLE_READ` mà quên xử lý `40001`).

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Không có đáp án ở đây; đáp án nằm trong [solutions.md](./solutions.md).)

1. Phân biệt ngắn gọn 4 hiện tượng: **Dirty Read**, **Non-Repeatable Read**, **Phantom Read**, và **Lost Update**. Tại sao trong PostgreSQL bạn không bao giờ gặp Dirty Read kể cả khi set `READ UNCOMMITTED`?
2. Trả lời thẳng câu hỏi phỏng vấn: **`READ COMMITTED` của PostgreSQL có ngăn được Lost Update không?** Giải thích sự khác nhau hoàn toàn giữa Read-Modify-Write ở app vs Atomic SQL `UPDATE` (`EvalPlanQual`).
3. **`REPEATABLE READ` của PostgreSQL khác chuẩn ANSI SQL-92 ở những điểm nào** (về Phantom Read và hành vi khi hai giao dịch sửa cùng 1 dòng)?
4. Khi hai giao dịch chạy ở `REPEATABLE READ` cùng update một dòng `id = 1`, tại sao giao dịch thứ 2 nhận `SQLSTATE 40001` và tại sao code retry lại **PHẢI đặt bên ngoài ranh giới transaction**?
5. Tại sao ngay cả ở `REPEATABLE READ` của PostgreSQL vẫn chưa thể coi là tương đương hoàn toàn với `SERIALIZABLE`? (Gợi ý xem tên bài [DB-11](../11-write-skew-serializable/README.md)).

---

## 10. Cheatsheet 1 trang

- **PostgreSQL Isolation Thực tế:**
  - `READ UNCOMMITTED` → thực chất chạy **`READ COMMITTED`**.
  - **`READ COMMITTED` (mặc định):** Chặn Dirty Read; **BỊ** Non-Repeatable Read, Phantom Read, và App-level Lost Update (RMW). Atomic SQL `UPDATE` an toàn nhờ row lock + **EPQ**.
  - **`REPEATABLE READ` (Snapshot Isolation):** Chặn Dirty, Non-Repeatable, **CẢ Phantom Read**, và Lost Update cùng 1 dòng (ném **`40001`**); **VẪN BỊ Write Skew** khác dòng.
  - **`SERIALIZABLE` (SSI):** Chặn sạch mọi anomaly (kể cả Write Skew), cần retry `40001`.
- **Chống Lost Update dưới `READ COMMITTED`:**
  1. `UPDATE tbl SET val = val + delta WHERE id = ?` (Atomic SQL / EPQ).
  2. `SELECT ... FOR UPDATE` (Pessimistic).
  3. `UPDATE tbl SET val = ?, version = version + 1 WHERE id = ? AND version = ?` (Optimistic).

---

## 11. Tài liệu tham khảo

- [PostgreSQL Documentation — Transaction Isolation](https://www.postgresql.org/docs/current/transaction-isolation.html) — bảng chuẩn SQL vs PG, hành vi Snapshot Isolation & First-Committer-Wins (`40001`), và EvalPlanQual dưới `READ COMMITTED`.
- [Ghi chú liên quan trong repo — Phantom Read](../../notes/phantom-read.md) — đối chiếu chi tiết chuẩn SQL & Next-Key Lock của InnoDB / DB2.
- [Ghi chú liên quan trong repo — Transaction Boundary](../../notes/transaction-boundary.md) — ranh giới transaction, lỗi nuốt exception & `UnexpectedRollbackException`.
- [Concept Decision — Pessimistic vs Optimistic Lock](../../concept-decisions/pessimistic-vs-optimistic-lock.md) — ma trận chọn lock theo tần suất tranh chấp.
- Martin Kleppmann, *Designing Data-Intensive Applications* — Chapter 7: Transactions (Weak Isolation Levels, Snapshot Isolation & Lost Updates).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
