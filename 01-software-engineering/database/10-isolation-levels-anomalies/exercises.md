# DB-10 · Bài tập — Isolation levels & anomalies

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nhớ & hiểu khái niệm | 5 | 20' |
| 🟡 L2 — Apply | Tái hiện & sửa anomaly trên PostgreSQL | 3 | 60–90' |
| 🔴 L3 — Deep | Debug mất tiền & lỗi `40001` / `25P02` trên prod | 1 | 2h |

---

## 🟢 L1 — Recall

### E1. `READ UNCOMMITTED` trong PostgreSQL
Nếu kết nối JDBC gọi `conn.setTransactionIsolation(Connection.TRANSACTION_READ_UNCOMMITTED)` rồi đọc một dòng đang được session khác `UPDATE` chưa `COMMIT`, dữ liệu trả về là giá trị mới hay cũ? Tại sao?

### E2. So sánh `REPEATABLE READ` trong PG vs Chuẩn ANSI SQL-92
Theo chuẩn ANSI SQL-92, `REPEATABLE READ` có thể gặp **Phantom Read**. Nếu bạn chạy `SELECT COUNT(*) FROM iso_contracts WHERE status = 'PENDING';` hai lần ở `REPEATABLE READ` trong PostgreSQL trong khi session khác chèn thêm một dòng `'PENDING'` và `COMMIT`, con số lần 2 có đổi giống trong lab `[2a]` hay giữ nguyên như `[2b]`? Tại sao?

### E3. Lost Update với Read-Modify-Write vs Atomic SQL dưới `READ COMMITTED`
Hai giao dịch đồng thời chạy dưới mức mặc định `READ COMMITTED` cùng muốn cộng `+100` và `+200` vào tài khoản có `amount = 1000`:
- Code X (Hibernate load → `setAmount` → `save`): kết quả cuối cùng có thể bằng bao nhiêu?
- Code Y (`UPDATE iso_contracts SET amount = amount + ? WHERE id = 1`): tại sao kết quả luôn bằng `1300`? Cơ chế nào bên trong Executor giúp Code Y làm được điều đó?

### E4. Khác biệt khi 2 transaction `REPEATABLE READ` sửa cùng 1 dòng vs dùng `FOR UPDATE`
Khi Tx1 và Tx2 chạy song song và cùng muốn sửa dòng `id = 1`:
- Ở `READ COMMITTED` + `SELECT ... FOR UPDATE`: điều gì xảy ra với Tx2?
- Ở `REPEATABLE READ` (không `FOR UPDATE`): điều gì xảy ra với Tx2 ngay sau khi Tx1 `COMMIT`?

### E5. Rủi ro đặt vòng lặp Retry bên TRONG `@Transactional`
Đúng hay Sai + Giải thích: *"Để xử lý lỗi `SQLSTATE 40001` khi dùng `REPEATABLE READ`, ta chỉ cần viết một vòng `for (int i = 0; i < 3; i++)` bên trong phương thức DAO, bắt `SQLException` có `getSQLState().equals("40001")` và chạy lại câu `UPDATE` trên cùng `Connection` / Transaction đó."*

---

## 🟡 L2 — Apply

### E6. Kiểm chứng hành vi của `EvalPlanQual` (`EPQ`) khi `WHERE` không còn khớp sau lock
**Bối cảnh:** Đọc phần [DB-10 README §3.2](./README.md#32-read-committed-mặc-định--câu-hỏi-read-committed-có-ngăn-lost-update-không-câu-hỏi-sâu-1) và mở [`IsolationAnomaliesLab.java`](./lab/src/main/java/com/lab/db/IsolationAnomaliesLab.java).
**Yêu cầu:**
1. Tạo một thí nghiệm 2 luồng tương tự `testAtomicSqlUpdateUnderReadCommitted` trên bảng `iso_contracts` (`id = 1, status = 'PENDING', amount = 1000`):
   - **Tx1:** `UPDATE iso_contracts SET status = 'CANCELLED' WHERE id = 1;` (giữ chưa commit trong `80 ms`).
   - **Tx2 (dưới `READ COMMITTED`):** chạy `UPDATE iso_contracts SET amount = amount + 500 WHERE id = 1 AND status = 'PENDING';`.
2. Dự đoán số dòng trả về (`executeUpdate()`) của Tx2 và giá trị `amount` cuối cùng sau khi cả hai `COMMIT`.
3. Chạy lại kịch bản y hệt nhưng đổi Tx2 sang **`REPEATABLE READ`** — quan sát kết quả thay đổi từ `0 rows updated` sang **`SQLSTATE 40001`**!
**Tiêu chí hoàn thành:**
- [ ] Chứng minh qua JUnit hoặc `main` rằng under `READ COMMITTED`, `EPQ` khiến `Tx2.executeUpdate() == 0` và `amount` vẫn bằng `1000`
- [ ] Chứng minh under `REPEATABLE READ`, `Tx2` ném `SQLException` với `SQLSTATE = "40001"`

<details><summary>💡 Hint</summary>

Dưới `READ COMMITTED`, khi Tx1 đổi `status = 'CANCELLED'` và `COMMIT`, Tx2 thức dậy từ hàng đợi lock, `EPQ` đọc lại tuple mới (`status = 'CANCELLED'`), kiểm tra lại điều kiện `WHERE status = 'PENDING'` → thấy **FALSE** → bỏ qua không cập nhật (`updateCount = 0`)! Ngược lại dưới `REPEATABLE READ`, PG nghiêm khắc không cho dùng giá trị mới sau snapshot → ném ngay `40001` (*could not serialize access due to concurrent update*)!
</details>

### E7. Triển khai bản sửa Optimistic Locking + Retry Loop an toàn cho `IsolationAnomaliesLab`
**Bối cảnh:** Trong [`IsolationAnomaliesLab.java`](./lab/src/main/java/com/lab/db/IsolationAnomaliesLab.java), cột `version INT NOT NULL DEFAULT 1` đã được tạo sẵn trên bảng `iso_contracts` nhưng chưa sử dụng!
**Yêu cầu:**
1. Viết một phương thức thử nghiệm chạy 2 thread đồng thời thực hiện Read-Modify-Write (`+100` và `+200`) dưới `READ COMMITTED` sử dụng **`version`**:
   `UPDATE iso_contracts SET amount = ?, version = version + 1 WHERE id = 1 AND version = ?`
2. Bọc vòng `retry` (tối đa 5 lần, mở/commit transaction mới hoặc retry trong loop) khi `updateCount == 0` hoặc `40001`.
3. Assert kết quả cuối cùng trong DB luôn bằng `1300` và `version == 3`.
**Tiêu chí hoàn thành:**
- [ ] Chạy test/runner không lỗi trên 10 lần lặp liên tiếp
- [ ] Log được số lần retry của thread thua cuộc trước khi thành công

<details><summary>💡 Hint</summary>

Mỗi lần retry phải thực hiện **đọc lại `(amount, version)` mới nhất** từ DB trước khi chạy lại `UPDATE ... WHERE id = 1 AND version = ?`! Nếu dùng `setAutoCommit(false)` hãy `rollback()` sạch trước khi sang vòng retry kế tiếp.
</details>

### E8. Thực hành đối chiếu SQL trên `psql` (`scripts/anomalies-demo.sql`)
**Bối cảnh:** Dùng 2 cửa sổ `psql` (qua `docker compose up -d` trong `lab/`) hoặc viết JUnit mở 2 `Connection` để chạy kịch bản trong [`scripts/anomalies-demo.sql`](./lab/scripts/anomalies-demo.sql).
**Yêu cầu:**
1. Tái hiện lần lượt `Non-Repeatable Read` + `Phantom Read` dưới `READ COMMITTED`.
2. Mở thêm dòng `REPEATABLE READ`: thử chạy câu `INSERT` ở Session B với giá trị `id = 5` trùng khóa chính nếu Session A (chạy `REPEATABLE READ`) cũng định `INSERT id = 5`, ghi nhận thông báo lỗi của PostgreSQL.
**Tiêu chí hoàn thành:**
- [ ] Ghi lại bảng kết quả từng bước vào `my-notes.md`
- [ ] Giải thích tại sao `REPEATABLE READ` chặn được Phantom Read của `SELECT`

<details><summary>💡 Hint</summary>

Ngay cả dưới `REPEATABLE READ`, `UNIQUE` / `PRIMARY KEY` index luôn kiểm tra trên **toàn bộ trạng thái hiện tại kể cả uncommitted/newly committed rows** (không thể chèn 2 dòng trùng PK dù hai snapshot độc lập nhau!).
</details>

---

## 🔴 L3 — Deep

### E9. Khủng hoảng thanh toán PROD-4105: Vừa mất số dư ví, vừa dính `25P02: current transaction is aborted` sau khi hotfix
**Tình huống (Ticket PROD-4105):**
Dịch vụ ví điện tử dùng Java + Spring + PostgreSQL 15 có hàm `creditWallet(walletId, delta)`:
- **Phiên bản V1** (mặc định `READ COMMITTED`): Load entity `Wallet` bằng JPA `findById`, cộng `wallet.setBalance(wallet.getBalance() + delta)`, gọi `walletRepository.save(wallet)`. Sau đợt flash sale khuyến mãi (2 webhook bắn cùng 1ms tới 1 ví), bộ phận đối soát phát hiện **482 ví bị hụt tiền** (tổng cộng mất dấu hàng chục triệu đồng cộng dồn!).
- **Hotfix V2** (dev vội vàng sửa lúc 2h sáng): Đổi sang `@Transactional(isolation = Isolation.REPEATABLE_READ)` và tự viết một vòng `while (attempt++ < 3)` **bên trong cùng hàm service `@Transactional` đó** để catch `CannotAcquireLockException / PSQLException` rồi thử chạy lại `save()`!
- Kết quả sau khi deploy **Hotfix V2**: Hết 100% lỗi hụt tiền, nhưng tỷ lệ lỗi HTTP 500 nhảy vọt với 2 log xen kẽ:
  1. `ERROR: could not serialize access due to concurrent update` (`SQLSTATE: 40001`)
  2. Ngay tiếp sau đó ở lần lặp thứ 2 trong `while`: **`ERROR: current transaction is aborted, commands ignored until end of transaction block` (`SQLSTATE: 25P02`)**!

**Yêu cầu:**
1. Giải thích **cơ chế gốc gây ra lỗi ở V1** (tại sao 2 webhook cách nhau vài trăm microsecond lại ghi đè nhau dưới `READ COMMITTED`?).
2. Giải thích **chính xác nguyên nhân xuất hiện `SQLSTATE 25P02` ở Hotfix V2** (tại sao vòng `while` catch `40001` bên trong `@Transactional` lại hỏng hoàn toàn trên PostgreSQL, và liên hệ tới [transaction-boundary.md](../../notes/transaction-boundary.md)?).
3. Thiết kế **bản sửa V3 chuẩn Senior** theo **2 phương án** khác nhau (Phương án A giữ `READ COMMITTED`, Phương án B vẫn dùng `REPEATABLE READ`) kèm phân tích ưu/nhược điểm từng phương án cho throughput cao.

**Tiêu chí hoàn thành:**
- [ ] Giải thích chính xác vòng đời aborted state (`25P02`) của transaction PostgreSQL
- [ ] V3 Phương án A và B đều loại bỏ 100% cả Lost Update lẫn `25P02`
- [ ] Đưa ra cách kiểm thử đa luồng (`CountDownLatch` / `ExecutorService`) để verify trước khi deploy

<details><summary>💡 Hint</summary>

1. Trên **PostgreSQL**, bất kỳ câu SQL nào gây ra lỗi bên trong một `BEGIN ... COMMIT` block (kể cả `40001`, `23505` duplicate key, hay divide by zero) đều chuyển **toàn bộ transaction hiện tại** sang trạng thái **aborted**. Bạn **không thể chạy tiếp** bất kỳ câu lệnh SQL nào khác cho đến khi gửi `ROLLBACK` (hoặc `ROLLBACK TO SAVEPOINT` — nhưng riêng với lỗi `40001` của `REPEATABLE READ`, *toàn bộ snapshot đã lỗi thời*, rollback về savepoint vẫn dùng snapshot cũ nên vẫn fail!).
2. Muốn retry `40001` ở Phương án B, **vòng retry phải bọc NGOÀI ranh giới `@Transactional`** (ví dụ gọi từ Bean A đã bật `@Retryable` sang Bean B mang `@Transactional`, hoặc dùng `TransactionTemplate` bên trong vòng `for`)!
3. Ở Phương án A (`READ COMMITTED`), đẩy thẳng thành **1 câu Atomic UPDATE** (`UPDATE wallets SET balance = balance + :delta WHERE id = :id RETURNING balance`) hoặc thêm `@Version` (vẫn nhớ retry bên ngoài `@Transactional` nếu gặp `OptimisticLockingFailureException`!).
</details>
