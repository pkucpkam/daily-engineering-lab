# DB-10 · Đáp án — Isolation levels & anomalies

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:** Đọc được **giá trị CŨ đã commit** (`1000` trong lab `[1]`), **KHÔNG bao giờ đọc được giá trị chưa commit (`9999`)**.

**Giải thích:**
- Kiến trúc MVCC in-heap của PostgreSQL lọc tất cả các tuple chưa commit thông qua trạng thái XID trong snapshot và `pg_xact`. Về mặt nội tại, PostgreSQL **không hỗ trợ chế độ đọc Dirty Read**, nên cú pháp `READ UNCOMMITTED` tự động được engine xử lý tương đương **`READ COMMITTED`**.
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:** Giữ nguyên con số cũ (**`3`**, giống lab `[2b]`), **KHÔNG bị Phantom Read tăng lên `4`**.

**Giải thích:**
- Chuẩn ANSI SQL-92 định nghĩa theo hướng cho phép dùng cơ chế lock đơn giản trên từng dòng đã đọc nên mới lọt Phantom Read khi có dòng *mới* `INSERT`.
- Nhưng PostgreSQL triển khai `REPEATABLE READ` bằng **Snapshot Isolation**: chụp một bức ảnh toàn cục (`xmin:xmax:xip_list`) ở câu query đầu tiên. Dòng `'PENDING'` mới được Tx B `INSERT` mang **`t_xmin >= snapshot.xmax`**, nên mọi câu `SELECT COUNT(*)` sau đó trong Tx A đều tự động bỏ qua dòng mới này!
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **Code X (Read-Modify-Write ở app):** Có thể bằng **`1200`** (hoặc `1100`), **mất trắng** phần cộng của transaction commit trước! Do `SELECT` dưới `READ COMMITTED` không đặt row lock, cả hai cùng đọc `1000`, tính riêng `1100` và `1200` rồi ghi đè lẫn nhau.
- **Code Y (Atomic SQL `SET amount = amount + ?`):** Luôn bằng **`1300`**, nhờ **Row Lock + `EvalPlanQual` (`EPQ`)**!
  - Khi Tx1 chạy `UPDATE`, nó giữ exclusive row lock trên dòng `id = 1`.
  - Tx2 tới sau phải **đứng chờ** cho tới khi Tx1 `COMMIT` (`1100`).
  - Sau đó, executor của PostgreSQL nhận thấy dòng vừa bị sửa đổi so với snapshot câu SQL của Tx2 nên chạy **`EPQ`**: đọc lại phiên bản `1100` mới commit, kiểm tra lại `WHERE id = 1` (vẫn khớp), rồi mới thực hiện `1100 + 200 = 1300`!
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **Dưới `READ COMMITTED` + `SELECT ... FOR UPDATE`:** Khi Tx1 đang giữ row lock trên `id = 1`, Tx2 gọi `SELECT ... FOR UPDATE` sẽ **bị block chờ** cho đến khi Tx1 `COMMIT`/`ROLLBACK`. Sau khi Tx1 commit giá trị `1100`, Tx2 mở khóa, nhận kết quả `1100` mới nhất, cộng `200` và commit `1300` (thành công cả hai).
- **Dưới `REPEATABLE READ` (không `FOR UPDATE`):** Khi Tx1 đang chạy `UPDATE` chưa commit, Tx2 chạy `UPDATE` vẫn phải **đợi Tx1 xong** để xem Tx1 có rollback không. Nhưng ngay khoảnh khắc Tx1 **`COMMIT`**, PostgreSQL áp dụng **First-Committer-Wins**: thấy dòng đã bị thay đổi sau khi Tx2 chụp snapshot → **ném ngay `SQLException` (`SQLSTATE = 40001`)**, hủy transaction của Tx2!
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:** **Sai.**

**Giải thích:**
- Thứ nhất, trên PostgreSQL, ngay khi gặp lỗi `40001`, toàn bộ transaction hiện tại đã rơi vào trạng thái **aborted** — mọi lệnh SQL kế tiếp chạy bên trong cùng transaction đó đều lập tức bị từ chối với **`SQLSTATE 25P02: current transaction is aborted`**!
- Thứ hai, kể cả nếu không có lỗi đó, bản chất của `REPEATABLE READ` là giữ **1 snapshot bất biến từ đầu transaction** — muốn giải quyết xung đột `40001`, bạn bắt buộc phải **`ROLLBACK` hoàn toàn transaction cũ và mở một transaction mới lấy snapshot mới** từ bên **ngoài** `@Transactional`!
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Hướng giải:**
1. **Dưới `READ COMMITTED`:**
   - Tx1 sửa `status = 'CANCELLED'`, giữ lock chưa commit.
   - Tx2 chạy `UPDATE iso_contracts SET amount = amount + 500 WHERE id = 1 AND status = 'PENDING';` → đứng chờ Tx1.
   - Tx1 `COMMIT`.
   - Tx2 tỉnh dậy, `EPQ` đọc lại dòng mới (`status = 'CANCELLED'`), thấy điều kiện `WHERE status = 'PENDING'` **không còn đúng nữa** → **`executeUpdate()` trả về `0`**, `amount` giữ nguyên `1000` (cực kỳ hợp lý theo nghiệp vụ hủy đơn!).
2. **Dưới `REPEATABLE READ`:**
   - Dù Tx2 có `WHERE status = 'PENDING'` bị trượt ở phiên bản mới hay không, chính vì dòng `id = 1` đã bị Tx1 sửa và commit sau snapshot của Tx2 → Tx2 **ném ngay `SQLException` (`SQLSTATE 40001`)** ngay tại câu `UPDATE`!
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Hướng giải:**
```java
public static int optimisticIncrementWithRetry(DataSource ds, int delta) throws Exception {
    int attempts = 0;
    while (true) {
        attempts++;
        try (Connection conn = ds.getConnection()) {
            conn.setAutoCommit(false);
            int curAmount;
            int curVersion;
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT amount, version FROM iso_contracts WHERE id = 1")) {
                rs.next();
                curAmount = rs.getInt(1);
                curVersion = rs.getInt(2);
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE iso_contracts SET amount = ?, version = version + 1 WHERE id = 1 AND version = ?")) {
                ps.setInt(1, curAmount + delta);
                ps.setInt(2, curVersion);
                int updated = ps.executeUpdate();
                if (updated == 1) {
                    conn.commit();
                    return attempts;
                }
                conn.rollback(); // Version conflict -> rollback sạch rồi sang vòng lặp đọc version mới!
            }
        }
        if (attempts >= 10) {
            throw new IllegalStateException("Exceeded optimistic retry limit");
        }
    }
}
```
Khi chạy 2 thread song song (`+100` và `+200`), 1 thread thành công ở `attempt=1` (`version: 1 -> 2`), thread kia nhận `updated=0`, rollback và đọc lại `version=2` (`amount=1100`), ghi `1300` (`version: 2 -> 3`) ở `attempt=2`!
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Hướng giải & Quan sát:**
- Theo kịch bản trong `scripts/anomalies-demo.sql`:
  - Dưới `READ COMMITTED`: Session A ban đầu thấy `amount = 1000`, `COUNT(*) = 3`; sau khi Session B commit, đọc lại nhảy thành `2000` và `4`.
  - Dưới `REPEATABLE READ`: cả `amount` và `COUNT(*)` trong Session A giữ nguyên `1000` và `3` (chống Phantom Read nhờ Snapshot Isolation).
  - Nếu cả Session A (`REPEATABLE READ`) và Session B cùng `INSERT INTO iso_contracts (id, ...) VALUES (5, ...)`: Session B commit trước → Session A dù snapshot cũ chưa thấy `id = 5` vẫn **bị lỗi `SQLSTATE 23505: duplicate key value violates unique constraint`**! Lý do: ràng buộc `UNIQUE`/`PRIMARY KEY` trong PostgreSQL kiểm tra trực tiếp index toàn cục để giữ toàn vẹn dữ liệu, không bị ẩn bởi snapshot của từng transaction.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án sự cố PROD-4105:**

**1. Nguyên nhân gốc của V1 (hụt tiền ở 482 ví):**
- Code V1 dùng `READ COMMITTED` kèm **Read-Modify-Write ở Java (`findById` → `+ delta` ở RAM → `save`)**.
- Hai webhook chạy song song cùng đọc `balance = B` (không có row lock), tự cộng `B + d1` và `B + d2` rồi tuần tự ghi đè nhau. Trong PostgreSQL `READ COMMITTED`, lần `UPDATE` sau ghi đè sạch thay đổi của lần `COMMIT` trước mà không báo lỗi (`SQLSTATE = OK`)!

**2. Nguyên nhân nổ `SQLSTATE 25P02` ở Hotfix V2:**
- Đổi sang `REPEATABLE READ` giúp PostgreSQL phát hiện 2 transaction cùng sửa 1 dòng ví và **chặn transaction thứ 2 bằng `SQLSTATE 40001`** (nên không còn mất tiền!).
- Nhưng dev viết vòng lặp `while` **BÊN TRONG `@Transactional`**: trong PostgreSQL, một khi bất kỳ lỗi SQL nào (`40001`) xảy ra trong block transaction, transaction đó chuyển ngay sang trạng thái **aborted**! Khi vòng `while` nhảy qua lần lặp 2 cố gọi `save()` trên **cùng kết nối + transaction đang aborted đó**, PostgreSQL từ chối mọi lệnh tiếp theo bằng lỗi **`25P02: current transaction is aborted, commands ignored until end of transaction block`** (tương tự cơ chế đánh dấu `Rollback-Only` dẫn tới `UnexpectedRollbackException` nêu trong [transaction-boundary.md](../../notes/transaction-boundary.md)!).

**3. Hai phương án sửa V3 chuẩn Senior:**
- **Phương án A (Khuyên dùng cho ví điện tử / high concurrency — giữ `READ COMMITTED`):**
  - Chuyển sang **Atomic SQL Update** tận dụng Row Lock + **EvalPlanQual (`EPQ`)** của PG (kèm check số dư âm nếu rút tiền):
    ```sql
    UPDATE wallets
    SET balance = balance + :delta, updated_at = now()
    WHERE id = :walletId AND balance + :delta >= 0
    RETURNING balance;
    ```
  - **Ưu điểm:** Không cần vòng retry `40001`, không giữ lock trước khi tính toán, không bao giờ xảy ra Lost Update hay `25P02`, đạt throughput tối đa ở `READ COMMITTED`.
  - *(Nếu nghiệp vụ phải tính bằng code Java phức tạp qua nhiều entity thì dùng **`SELECT ... FOR UPDATE`** hoặc **`@Version` Optimistic Lock kèm retry đặt NGOÀI `@Transactional`**).*
- **Phương án B (Dùng `REPEATABLE READ` đúng cách):**
  - Tách phần retry ra lớp Caller **NẰM NGOÀI ranh giới transaction** (`@Retryable(retryFor = {TransientDataAccessException.class})` trên method KHÔNG có `@Transactional` → gọi sang Bean khác mang `@Transactional(isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)`). Mỗi lần retry là một **`BEGIN ...` mới với snapshot mới**!
  - **Nhược điểm:** Khi hàng chục request đập cùng lúc vào 1 ví hot, tỷ lệ abort `40001` tăng cao hơn hàng đợi lock `FOR UPDATE` / Atomic SQL.

**4. Kiểm chứng bằng Java test đa luồng:**
- Dùng `ExecutorService` + `CountDownLatch` bắn 20 thread đồng thời cộng `+100` vào cùng `wallet_id = 1` trong test JUnit (`Testcontainers` / `EmbeddedPostgres`) và assert `balance == initial + 2,000` với `0` exception chưa xử lý!
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. **4 hiện tượng & Dirty Read:** Dirty Read = đọc dữ liệu chưa commit của tx khác; Non-Repeatable Read = đọc lại cùng 1 dòng thấy đổi giá trị; Phantom Read = chạy lại cùng query phạm vi thấy thêm/bớt dòng; Lost Update = 2 tx cùng đọc 1 giá trị rồi ghi đè mất cập nhật của nhau. PG không bao giờ bị Dirty Read vì mọi `READ UNCOMMITTED` được map trực tiếp thành `READ COMMITTED` trên nền MVCC snapshot.
2. **`READ COMMITTED` & Lost Update:** **KHÔNG ngăn được** nếu app dùng Read-Modify-Write (`SELECT` → tính ở Java → `UPDATE SET bal = ?`). Nhưng **CÓ ngăn được** nếu dùng **Atomic SQL `SET bal = bal + ?`** (hoặc `SELECT ... FOR UPDATE`), vì row lock buộc tx sau chờ tx trước commit rồi **`EvalPlanQual` (`EPQ`)** đọc lại giá trị mới vừa commit làm đầu vào!
3. **`REPEATABLE READ` PG vs Chuẩn SQL:** (a) Chuẩn SQL chỉ cấm Dirty & Non-Repeatable Read (cho phép Phantom Read), còn PG dùng **Snapshot Isolation nên chặn luôn Phantom Read**; (b) PG xử lý xung đột ghi cùng dòng bằng *First-Committer-Wins* lạc quan (ném `40001` cho người đến sau).
4. **`40001` & vị trí Retry loop:** Khi tx1 commit trước làm đổi tuple phiên bản sau snapshot của tx2, PG ném `40001` để chặn Lost Update. Retry **phải đặt bên ngoài transaction** vì lỗi làm toàn bộ transaction PG sang trạng thái `aborted` (`25P02`) VÀ vì tx2 bắt buộc phải `ROLLBACK` rồi mở transaction mới lấy snapshot mới!
5. **`REPEATABLE READ` vs `SERIALIZABLE`:** Dù `REPEATABLE READ` của PG chặn sạch Dirty, Non-Repeatable, Phantom Read và Lost Update cùng dòng, Snapshot Isolation **vẫn để lọt Write Skew** (khi 2 tx đọc giao nhau nhưng ghi vào 2 dòng *khác nhau* làm vi phạm bất biến tổng thể) — muốn chặn triệt để phải dùng `SERIALIZABLE` (SSI, bài [DB-11](../11-write-skew-serializable/README.md)).
</details>
