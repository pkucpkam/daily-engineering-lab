# DB-11 · Bài tập — Write skew & SERIALIZABLE (SSI)

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nhớ & hiểu khái niệm | 5 | 15' |
| 🟡 L2 — Apply | Viết code / phân tích tình huống cụ thể | 3 | 60–90' |
| 🔴 L3 — Deep | Debug, thiết kế, đo đạc, tình huống mở | 1 | 2–3h |
| 🏆 Challenge | Mini-project gắn với capstone | 1 | cuối tuần |

---

## 🟢 L1 — Recall

### E1. Phân loại anomaly
Với mỗi tình huống, nói đó là **Lost Update**, **Write Skew** hay **không phải anomaly**, và `REPEATABLE READ` của PG có chặn được không:
1. Hai request cùng `SELECT stock` → tính `stock - 1` ở Java → `UPDATE product SET stock = ?` cho cùng sản phẩm.
2. Hai request đặt phòng A lúc 9h–10h: mỗi request `SELECT` thấy chưa có booking trùng giờ → `INSERT` booking của mình.
3. Hai request cùng `UPDATE account SET balance = balance - 100 WHERE id = 7`.
4. Vợ rút 700 từ tài khoản A, chồng rút 700 từ tài khoản B; quy tắc: `A + B ≥ 0`, ban đầu `A = B = 500`. Mỗi người đọc tổng `A + B` trước khi rút.

### E2. Đúng hay sai? Giải thích.
1. SIRead lock làm transaction khác phải chờ cho đến khi transaction giữ nó commit.
2. Trong `SERIALIZABLE`, một transaction chỉ `SELECT` không bao giờ bị lỗi `40001`.
3. Nếu chỉ API "xin nghỉ" chạy `SERIALIZABLE`, còn job đổi ca chạy `READ COMMITTED`, invariant vẫn được bảo vệ đầy đủ.
4. Lỗi `40001` của `SERIALIZABLE` chỉ có thể nổ ra ở câu `COMMIT`.
5. `SERIALIZABLE READ ONLY DEFERRABLE` có thể phải chờ trước khi bắt đầu chạy, nhưng sau đó không bao giờ bị abort vì serialization.

### E3. Đọc thông điệp lỗi
Bạn thấy 2 dòng log sau trong cùng một ngày. Mỗi dòng nói gì về **loại xung đột** và **isolation level** có thể đang dùng?
```text
ERROR: could not serialize access due to concurrent update
ERROR: could not serialize access due to read/write dependencies among transactions
```

### E4. Seq Scan và SSI
Giải thích bằng 3–5 câu vì sao một bảng thiếu index có thể làm tỉ lệ `40001` tăng vọt dù các request chạm vào dữ liệu khác nhau. Nêu tên view và cột để kiểm chứng điều đó trên DB đang chạy.

### E5. Retry ở đâu?
Code Spring sau có vấn đề gì? Sửa lại (mô tả hoặc code).
```java
@Transactional(isolation = Isolation.SERIALIZABLE)
public void requestLeave(int shiftId, String doctor) {
    for (int i = 0; i < 3; i++) {
        try {
            if (repo.countOnDuty(shiftId) >= 2) repo.goOff(shiftId, doctor);
            return;
        } catch (CannotSerializeTransactionException e) {
            // thử lại
        }
    }
}
```

---

## 🟡 L2 — Apply

### E6. Materialize the conflict
**Bối cảnh:** Bạn không được đổi isolation level mặc định (`READ COMMITTED`) của hệ thống. Bảng `on_call` có thể có **thêm bác sĩ mới được INSERT** vào ca bất kỳ lúc nào, nên `FOR UPDATE` các dòng hiện có là không đủ.
**Yêu cầu:**
1. Thiết kế bảng `shifts(id, ...)` và luồng "xin nghỉ" dùng khóa dòng cha.
2. Viết test JUnit tái hiện 2 transaction đồng thời (dùng `CountDownLatch` để T2 chắc chắn phải chờ T1) và chứng minh invariant được giữ.
3. Chạy **cùng** test đó với `REPEATABLE READ` (chỉ khóa dòng cha, không sửa) — kết quả là gì? Giải thích. Sau đó sửa để `REPEATABLE READ` cũng đúng.

**Input:** bảng/schema trong [`lab/scripts/01-schema.sql`](./lab/scripts/01-schema.sql); có thể dựa vào `WriteSkewLab.twoDoctorsForUpdate`.
**Tiêu chí hoàn thành:**
- [ ] Test `READ COMMITTED` + khóa dòng cha: kết quả `OFF, REFUSED`, còn `1` người.
- [ ] Test `REPEATABLE READ` + chỉ khóa: ghi lại kết quả thực tế và giải thích bằng khái niệm *snapshot chụp lúc nào*.
- [ ] Bản sửa cho `REPEATABLE READ`: kết quả có một bên nhận `40001`, còn `1` người.

<details><summary>💡 Hint</summary>

Trong `REPEATABLE READ`, snapshot được chụp ở **câu lệnh đầu tiên** của transaction — kể cả khi câu đó phải chờ lock. Điều gì xảy ra nếu T1 không chỉ khóa mà còn `UPDATE` dòng cha?
</details>

### E7. Retry template cho JDBC thuần (Java 7)
**Bối cảnh:** Codebase legacy chạy Java 7, không có Spring, không có lambda.
**Yêu cầu:** Viết `LegacyRetryTemplate` với API `execute(int isolation, TxCallback<T> cb)`:
- mỗi lần thử: lấy connection mới → `setAutoCommit(false)` → isolation → callback → commit;
- chỉ retry `40001` và `40P01` (duyệt cả chuỗi `getCause()`); lỗi khác ném ngay;
- tối đa N lần, backoff lũy thừa có **full jitter**;
- luôn rollback + close.

Viết 2 test: (a) 6 bác sĩ cùng xin nghỉ đồng thời trong 1 ca dưới `SERIALIZABLE` → đúng 5 người được nghỉ, còn 1; (b) lỗi `division by zero` không bị retry (đúng 1 lần thử).
**Tiêu chí hoàn thành:**
- [ ] Code compile với cú pháp Java 7 (không lambda/`var`/record trong template).
- [ ] 2 test pass; ghi số lần retry quan sát được ở test (a) qua 5 lần chạy.

<details><summary>💡 Hint</summary>

Vì sao **full jitter** (`random(0, cap)`) tốt hơn "cap cố định" khi 6 transaction cùng bị abort một lúc? Nghĩ về việc chúng sẽ va nhau lần thứ hai.
</details>

### E8. Đo chi phí theo mức contention
**Bối cảnh:** Team muốn bật `SERIALIZABLE` toàn hệ thống và hỏi "chậm hơn bao nhiêu?".
**Yêu cầu:** Dùng `WriteSkewLab.workload` chạy 3 chế độ với số ca `2, 4, 16, 64, 256, 1024` (8 thread × 1.000 op). Vẽ bảng (hoặc biểu đồ) `ops/s` và `retries/op` theo số ca.
**Tiêu chí hoàn thành:**
- [ ] Bảng 18 dòng có số đo thật + cấu hình máy.
- [ ] Chỉ ra điểm (số ca) mà `SERIALIZABLE_RETRY` chậm hơn `READ_COMMITTED_FOR_UPDATE` dưới 15%.
- [ ] Một đoạn 5–8 câu trả lời câu hỏi của team, có điều kiện kèm theo (contention, index, retry).

<details><summary>💡 Hint</summary>

Viết thêm một `main` nhỏ hoặc test có `@Disabled` gọi `workload` trong vòng lặp. Nhớ `setup` được gọi trong `workload` nên mỗi lần đo là bảng mới.
</details>

---

## 🔴 L3 — Deep

### E9. Sự cố: "Ngân sách phòng ban bị vượt"
**Tình huống (ticket):**
> *FIN-2291 — Phòng Marketing có hạn mức chi 100.000.000đ/tháng. Báo cáo cuối tháng 11 cho thấy tổng chi là 118.600.000đ. Hệ thống phải chặn mọi khoản chi làm vượt hạn mức. Không có lỗi trong log ứng dụng. Ngày 28/11 có đợt chạy import hóa đơn từ file Excel (job batch, 4 thread).*

Code duyệt chi (rút gọn):
```java
// DAO, Java 7, JDBC thuần, isolation mặc định của datasource
long spent = queryLong(c, "SELECT coalesce(sum(amount),0) FROM expense WHERE dept_id=? AND month=?", dept, month);
long limit = queryLong(c, "SELECT monthly_limit FROM dept_budget WHERE dept_id=?", dept);
if (spent + amount > limit) throw new BudgetExceededException();
exec(c, "INSERT INTO expense(dept_id, month, amount, ...) VALUES (?,?,?,...)", ...);
c.commit();
```
Log của job import ngày 28/11 (trích):
```text
09:14:02.118 [import-2] INFO  approved expense 9.800.000 dept=MKT spent_before=91.200.000
09:14:02.121 [import-4] INFO  approved expense 8.600.000 dept=MKT spent_before=91.200.000
09:14:02.125 [import-1] INFO  approved expense 9.000.000 dept=MKT spent_before=91.200.000
```

**Yêu cầu:**
1. Đưa ra ≥ 3 giả thuyết (bao gồm cả giả thuyết *không* liên quan đến concurrency), cách kiểm chứng từng cái.
2. Kết luận root cause, chỉ ra dòng log nào là bằng chứng quyết định và vì sao.
3. Đề xuất **2 cách sửa khác nhau** (một dùng khóa, một dùng `SERIALIZABLE`), phân tích ưu/nhược cho bối cảnh: job import 4 thread + màn hình web.
4. Viết test tái hiện lỗi và chứng minh cả hai cách sửa (có thể dựa trên lab).
5. Đề xuất phòng ngừa (code review checklist, metric, test).

**Tiêu chí hoàn thành:**
- [ ] Test tái hiện cho thấy tổng chi > hạn mức với code gốc.
- [ ] 2 bản sửa đều cho tổng chi ≤ hạn mức với 4 thread × 50 khoản chi ngẫu nhiên.
- [ ] Giải thích vì sao `FOR UPDATE` trên các dòng `expense` hiện có **không** đủ.

<details><summary>💡 Hint</summary>

Ba dòng log cùng `spent_before=91.200.000` trong 7ms. Đây là write skew dạng "INSERT dòng mới" — không có dòng nào để `FOR UPDATE` cả. Dòng nào có thể đóng vai "dòng cha"?
</details>

---

## 🏆 Challenge (tùy chọn)
**Gắn với:** Project trong `04-projects/` có nghiệp vụ đặt chỗ/hạn mức (ví dụ đặt lịch, kho hàng).
**Mô tả:** Tìm 3 invariant liên-dòng trong project. Với mỗi invariant: (1) viết test concurrency tái hiện vi phạm, (2) chọn giải pháp theo thứ tự ưu tiên *constraint → khóa → SERIALIZABLE*, (3) đo overhead.
**Definition of Done:** 3 test xanh; mỗi lựa chọn có 1 đoạn lý do ngắn kèm số đo; nếu dùng `SERIALIZABLE` thì có metric đếm retry.
