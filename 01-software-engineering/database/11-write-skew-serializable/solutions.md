# DB-11 · Đáp án — Write skew & SERIALIZABLE (SSI)

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

| # | Loại | RR của PG chặn? | Vì sao |
| :--- | :--- | :---: | :--- |
| 1 | **Lost Update** | ✅ (`40001 ... concurrent update`) | Hai tx ghi **cùng một dòng** → first-updater-wins |
| 2 | **Write Skew** (dạng phantom: INSERT dòng mới) | ❌ | Mỗi bên INSERT một dòng **mới, khác nhau**; không có dòng nào bị ghi hai lần |
| 3 | **Không phải anomaly** | (không cần) | `balance = balance - 100` là atomic: tx thứ hai chờ row lock, rồi dưới RC dùng EPQ đọc giá trị mới; dưới RR thì nhận `40001` |
| 4 | **Write Skew** | ❌ | Đọc chung `{A, B}`, ghi `A` và `B` khác nhau. Kết quả `A = -200, B = -200`, tổng `-400` |

**Sai phổ biến:** coi (2) là Lost Update vì "hai người cùng đặt một phòng". Lost Update cần một *dòng chung bị ghi đè*; ở đây không có — phòng là điều kiện đọc, không phải dòng được ghi. Coi (3) là Lost Update vì "hai người cùng trừ tiền": sai, vì phép tính nằm trong DB, không đi qua Java.
</details>

### E2
<details><summary>Xem đáp án</summary>

1. **Sai.** SIRead lock không bao giờ chặn. Nó chỉ là bản ghi để phát hiện xung đột rw sau này. (Lab `[5]`: transaction giữ SIRead lock, transaction khác vẫn ghi được ngay.)
2. **Sai.** Transaction chỉ đọc vẫn có thể là `T_in` hoặc pivot trong mẫu nguy hiểm (ví dụ *read-only anomaly* trên PG Wiki SSI) và bị abort. Ngoại lệ: `READ ONLY DEFERRABLE`.
3. **Sai.** Đảm bảo của SSI chỉ áp dụng giữa các transaction cùng `SERIALIZABLE`. Ghi từ transaction `READ COMMITTED` không được kiểm tra như transaction serializable.
4. **Sai.** Có thể nổ ở `SELECT`, `UPDATE`/`DELETE`, hoặc `COMMIT` (lab `[2]` nổ ở commit — *"during commit attempt"*). Vì vậy `commit()` phải nằm trong vùng bắt lỗi của vòng retry.
5. **Đúng.** PG chờ một *safe snapshot* (không có transaction serializable đọc–ghi đồng thời nào có thể làm snapshot đó trở nên nguy hiểm), sau đó transaction chạy không cần SIRead lock và không thể bị serialization failure.
</details>

### E3
<details><summary>Xem đáp án</summary>

- *"due to concurrent update"* — xung đột **ghi–ghi trên cùng một dòng** (first-updater-wins). Xuất hiện ở `REPEATABLE READ` **hoặc** `SERIALIZABLE`. Nghĩa là: có hai luồng cùng sửa một dòng; nếu thường xuyên → có dòng nóng.
- *"due to read/write dependencies among transactions"* — xung đột **rw-antidependency** do SSI phát hiện. **Chỉ** xuất hiện ở `SERIALIZABLE`. Nghĩa là: có luồng đọc dữ liệu mà luồng khác ghi; nếu nhiều bất thường → kiểm tra Seq Scan / lock promotion (false positive).

Cả hai cùng SQLSTATE `40001`, cùng cách xử lý (retry), nhưng hướng điều tra khác nhau.
</details>

### E4
<details><summary>Xem đáp án</summary>

Seq Scan đọc *mọi* page của bảng, nên PG đặt **một SIRead lock cấp relation** thay vì từng tuple. Từ lúc đó, **mọi** lần ghi của bất kỳ transaction serializable đồng thời nào vào bảng đó đều tạo cạnh rw với transaction đã scan — dù về nghiệp vụ không liên quan. Hai transaction cùng Seq Scan và cùng ghi → hai cạnh ngược chiều → một bên bị abort. Lab `[5a]`: ca `1` và ca `2000` vẫn `40001`; có index (`[5b]`) thì khóa chỉ còn `page:on_call_shift_idx` + `tuple:on_call` → cả hai commit.

Kiểm chứng: `pg_locks` lọc `mode = 'SIReadLock'`, xem cột `locktype` (`relation` / `page` / `tuple`) và `relation::regclass`. Kết hợp `EXPLAIN` các query trong transaction để xác nhận Seq Scan.

**Sai phổ biến:** "Seq Scan chậm nên transaction dài hơn nên dễ xung đột hơn" — có phần đúng, nhưng nguyên nhân chính là **độ thô của khóa**, không phải thời gian. Ngay cả với bảng nhỏ, Seq Scan rất nhanh vẫn tạo false positive.
</details>

### E5
<details><summary>Xem đáp án</summary>

Ba lỗi:
1. **Vòng retry nằm trong `@Transactional`** → cả vòng chạy trong *một* transaction. Sau lỗi đầu tiên, transaction ở trạng thái aborted; lần thử thứ hai nhận `25P02` (hoặc Spring đã đánh dấu rollback-only → `UnexpectedRollbackException` ở cuối).
2. **Lỗi thường nổ ở `COMMIT`**, mà commit do proxy `@Transactional` thực hiện *sau khi method return* → `catch` bên trong không bao giờ bắt được.
3. **Nuốt lỗi sau 3 lần** → method return bình thường dù không làm gì.

Sửa: tách retry ra ngoài ranh giới transaction.

```java
@Service
class LeaveFacade {                          // KHÔNG @Transactional
    private final LeaveService tx;           // bean khác → đi qua proxy
    public void requestLeave(int shiftId, String doctor) {
        for (int attempt = 1; ; attempt++) {
            try {
                tx.requestLeaveOnce(shiftId, doctor);   // mỗi lần = 1 transaction mới
                return;
            } catch (CannotSerializeTransactionException | DeadlockLoserDataAccessException e) {
                if (attempt >= 5) throw e;
                sleepWithJitter(attempt);
            }
        }
    }
}

@Service
class LeaveService {
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public void requestLeaveOnce(int shiftId, String doctor) { ... }
}
```

Lưu ý: gọi `this.requestLeaveOnce()` từ cùng class sẽ **bỏ qua proxy** → không có transaction mới (học ở ARCH-03). Spring Retry (`@Retryable`) cũng phải đặt ở bean bên ngoài hoặc có `order` cao hơn transaction advice.
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Hướng giải:** biến điều kiện "tập dòng on_call của ca X" thành **một dòng có thể khóa**: `shifts(id)`. Mọi luồng thay đổi on_call của ca X **phải** `SELECT ... FROM shifts WHERE id = X FOR UPDATE` trước tiên. Kể cả INSERT bác sĩ mới cũng phải khóa dòng cha → chặn được cả phantom.

Lời giải chạy được: [`MaterializedConflictSolutionTest.java`](./lab/solutions/lab/database/ssi/solutions/MaterializedConflictSolutionTest.java).

**Kết quả thực đo (PG 14.15):**

| Cấu hình | T1 | T2 | Còn trực |
| :--- | :--- | :--- | ---: |
| `READ COMMITTED` + chỉ khóa dòng cha | `OFF` | `REFUSED` | 1 ✅ |
| `REPEATABLE READ` + chỉ khóa dòng cha | `OFF` | `OFF` | **0** ❌ |
| `REPEATABLE READ` + khóa **và `UPDATE shifts SET version = version + 1`** | `OFF` | `40001` | 1 ✅ |

**Vì sao RR + chỉ khóa vẫn sai:** trong `REPEATABLE READ`, snapshot được chụp ở **câu lệnh đầu tiên** của transaction — chính là câu `FOR UPDATE` — *trước khi* T2 bắt đầu chờ. Khi T1 commit và T2 được nhả, dòng `shifts` không bị T1 sửa (chỉ bị khóa) nên T2 không gặp first-updater-wins; câu `count(*)` tiếp theo của T2 vẫn dùng snapshot cũ → thấy `2`. Dưới `READ COMMITTED`, mỗi câu lấy snapshot mới → câu `count(*)` sau khi được nhả thấy `1`.

**Vì sao bản sửa RR đúng:** T1 *sửa* dòng `shifts`. T2 `FOR UPDATE` trên dòng đã bị sửa bởi transaction commit sau snapshot của T2 → `40001 ... concurrent update` → retry → lần sau thấy `1`.

**Sai phổ biến:** "Đã `FOR UPDATE` thì chắc chắn an toàn ở mọi isolation level". Khóa chỉ tuần tự hóa *thời điểm*, còn *dữ liệu nhìn thấy* phụ thuộc snapshot.
</details>

### E7
<details><summary>Xem đáp án</summary>

Lời giải: [`LegacyRetryTemplate.java`](./lab/solutions/lab/database/ssi/solutions/LegacyRetryTemplate.java) + [`LegacyRetryTemplateTest.java`](./lab/solutions/lab/database/ssi/solutions/LegacyRetryTemplateTest.java) (test (a) viết bằng anonymous class, đúng cú pháp Java 7).

Các điểm then chốt:
- Mỗi lần thử lấy connection mới và `close()` trong `finally` — trên app server, `close()` trả connection về pool; pool sẽ rollback nếu còn transaction dở.
- `isTransient` duyệt `getCause()` vì wrapper của datasource có thể bọc `PSQLException`.
- **Full jitter**: `sleep(random(1, base × 2^attempt))`. Với 6 transaction bị abort cùng lúc, nếu sleep cố định (ví dụ đúng 10ms) chúng sẽ thức dậy cùng lúc và va nhau lần nữa; jitter dàn đều thời điểm thử lại.
- Test (b) khẳng định `lastAttempts() == 1` cho `division by zero` — lỗi nghiệp vụ/lập trình không bao giờ được retry.

**Kết quả mong đợi:** test (a) luôn xanh với `5` người nghỉ, `1` người ở lại; số retry dao động giữa các lần chạy (thường vài lần đến vài chục lần với 6 thread cùng xuất phát qua `CyclicBarrier`).

**Sai phổ biến:** retry cả `SQLException` nói chung → lỗi constraint `23502` hay timeout mạng bị lặp lại vô ích, làm chậm và che giấu bug.
</details>

### E8
<details><summary>Xem đáp án</summary>

**Kết quả mong đợi (xu hướng — số tuyệt đối phụ thuộc máy):**
- Số ca nhỏ (2–4): `SERIALIZABLE_RETRY` chậm hơn `READ_COMMITTED_FOR_UPDATE` khoảng **2–3×**, `retries/op` ~0,3–0,5. Tham chiếu máy người soạn, 4 ca: `2009` vs `5952 op/s`, `3249` retry / `8000` op.
- Từ khoảng vài chục ca trở lên: chênh lệch thu hẹp dưới ~15%. Tham chiếu 200 ca: `6385` vs `7005 op/s` (~9%), `237` retry / `8000` op.
- `REPEATABLE_READ_UNSAFE` luôn có `violations > 0` khi số ca nhỏ — nó nhanh vì **sai**.

**Câu trả lời mẫu cho team:** *"Chi phí của SERIALIZABLE không phải một con số cố định. Khi dữ liệu bị tranh chấp ít (đa số request chạm dữ liệu khác nhau), overhead đo được dưới 10%. Khi có dữ liệu nóng, overhead bị chi phối bởi tỉ lệ retry và có thể lên 2–3× thông lượng. Điều kiện để bật: (1) có retry framework dùng chung, (2) các query trong transaction có index (tránh Seq Scan → false positive), (3) có metric tỉ lệ retry. Với các điểm nóng đã biết, vẫn nên dùng atomic UPDATE hoặc khóa có chủ đích."*
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**1. Giả thuyết & cách kiểm chứng**

| # | Giả thuyết | Kiểm chứng | Kết quả |
| :--- | :--- | :--- | :--- |
| H1 | Write skew: nhiều thread cùng đọc `sum` trước khi bên kia INSERT | Log có nhiều dòng cùng `spent_before` trong vài ms; tái hiện bằng test đồng thời | **Khớp** — 3 dòng `spent_before=91.200.000` trong 7ms |
| H2 | Hạn mức bị sửa giữa tháng (ai đó tăng limit rồi giảm lại) | Audit log / lịch sử `dept_budget`; `xmin` của dòng | Không có thay đổi → loại |
| H3 | Job import bỏ qua kiểm tra hạn mức (đường code khác) | Đọc code job; log có dòng `approved` với `spent_before` → có gọi kiểm tra | Loại |
| H4 | Khoản chi bị ghi sai tháng / sai phòng ban | `SELECT month, dept_id, count(*)` các khoản import ngày 28/11 | Loại (nếu đúng tháng/phòng) |
| H5 | Lỗi làm tròn / đơn vị tiền tệ | So tổng trên Excel nguồn với DB | Loại |

**2. Root cause:** write skew dạng *INSERT dòng mới* dưới `READ COMMITTED`. Ba thread import đọc `sum = 91.200.000` gần như cùng lúc, mỗi thread thấy `91,2 + 9,8 ≤ 100` (hoặc 8,6 / 9,0), mỗi thread INSERT một dòng **mới, khác nhau** → tổng `91,2 + 9,8 + 8,6 + 9,0 = 118,6` triệu, khớp báo cáo. Bằng chứng quyết định: **cùng giá trị `spent_before`** ở 3 thread khác nhau với các khoản cộng lại vượt hạn mức — nếu chạy tuần tự, `spent_before` của thread thứ hai phải là `101.000.000`. `REPEATABLE READ` cũng không cứu được (không dòng nào bị ghi hai lần).

**Vì sao `FOR UPDATE` trên `expense` không đủ:** `SELECT ... FROM expense WHERE dept_id=? AND month=? FOR UPDATE` chỉ khóa các dòng **đã tồn tại**. Xung đột nằm ở các dòng **sắp được INSERT** — không có gì để khóa. (Thêm nữa, không dùng được `sum(...) FOR UPDATE` vì aggregate.)

**3. Hai cách sửa**

```sql
-- Cách A: khóa dòng cha dept_budget (READ COMMITTED) — TRƯỚC khi tính tổng
SELECT monthly_limit FROM dept_budget WHERE dept_id = ? FOR UPDATE;
SELECT coalesce(sum(amount),0) FROM expense WHERE dept_id = ? AND month = ?;
-- if ... INSERT ...; COMMIT;
```

```text
Cách B: giữ nguyên SQL, chạy transaction ở SERIALIZABLE + LegacyRetryTemplate.
Bắt buộc có index (dept_id, month) trên expense để SIRead lock là page-level
(INSERT vào cùng page index sẽ bị phát hiện), không thì Seq Scan → khóa cả bảng
→ mọi phòng ban xung đột lẫn nhau.
```

| | A: khóa dòng cha | B: SERIALIZABLE + retry |
| :--- | :--- | :--- |
| Đúng | ✅ | ✅ |
| Song song trong *cùng* phòng ban | Tuần tự hoàn toàn (4 thread import cùng MKT = 1 thread) | Song song lạc quan, abort khi đụng |
| Phòng ban khác nhau | Song song | Song song (nếu có index) |
| Thay đổi code | 1 câu SQL ở *mọi* đường ghi expense | Retry wrapper + isolation; SQL giữ nguyên |
| Rủi ro | Quên khóa ở một đường ghi mới (ví dụ màn hình điều chỉnh) | Quên retry; có đường ghi chạy RC |
| Bối cảnh job 4 thread + web | **Phù hợp hơn**: contention cao trong 1 phòng ban → B sẽ retry rất nhiều | Phù hợp khi tải phân tán đều nhiều phòng ban |

**4. Test:** [`BudgetIncidentSolutionTest.java`](./lab/solutions/lab/database/ssi/solutions/BudgetIncidentSolutionTest.java) — 4 thread × 50 khoản ngẫu nhiên 1–5 triệu, hạn mức 100 triệu. Kết quả thực đo: `ORIGINAL` → tổng **> 100.000.000** (test khẳng định); `PARENT_LOCK` và `SERIALIZABLE` → **≤ 100.000.000**.

**5. Phòng ngừa**
- Checklist code review: *"Có `SELECT` tổng/đếm/tồn tại ngay trước `INSERT`/`UPDATE` không? Invariant là gì? Ai giữ nó khi đồng thời?"*
- Test concurrency bắt buộc cho mọi nghiệp vụ có hạn mức (pattern như test trên, chạy trong CI).
- Metric/alert nghiệp vụ: job đối soát hằng ngày `sum(expense) > monthly_limit` → cảnh báo sớm thay vì đợi báo cáo cuối tháng.
- Job import: cân nhắc xử lý theo phòng ban (partition theo `dept_id` cho từng thread) → giảm contention tự nhiên.

**Sai phổ biến:** "Thêm `synchronized` vào method duyệt chi" — chỉ đúng trong một JVM; web và job import chạy ở hai process (hoặc nhiều node) → vẫn race. Khóa phải nằm ở DB.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. `r1(alice,bob) r2(alice,bob) w1(alice) w2(bob) c1 c2`. First-updater-wins chỉ kiểm tra khi **ghi**: dòng sắp ghi có bị transaction khác (commit sau snapshot) sửa chưa. T2 ghi `bob` — không ai khác sửa `bob` → không kích hoạt. Snapshot Isolation không lưu thông tin "đã đọc gì" nên không thể biết T2 dựa vào giá trị cũ của `alice`.
2. SIRead lock là predicate lock ghi lại *vùng dữ liệu một transaction serializable đã đọc* (tuple/page/relation). Không chặn vì mục đích chỉ để phát hiện rw-antidependency khi có ai ghi vào vùng đó. Phải giữ sau commit vì một transaction đồng thời (bắt đầu trước khi ta commit) vẫn có thể ghi vào vùng ta đã đọc *sau đó*, tạo cạnh rw liên quan đến ta — cần thông tin đó để phát hiện mẫu nguy hiểm.
3. Pivot là transaction có cả cạnh rw đi vào và cạnh rw đi ra (`T_in →rw T_pivot →rw T_out`). Theo Fekete et al., mọi chu trình dưới SI đều chứa mẫu này, nên tìm mẫu là đủ để không bỏ lọt anomaly, trong khi rẻ hơn nhiều so với dựng và duyệt toàn bộ đồ thị. Hệ quả: có false positive — mẫu xuất hiện nhưng không khép thành chu trình vẫn bị abort.
4. Retry toàn transaction từ BEGIN; rollback trước; đọc lại dữ liệu; chỉ retry `40001`/`40P01` (cân nhắc `23505`/`23P01`); giới hạn số lần; backoff có jitter; không side effect ngoài DB trong khối retry; `COMMIT` nằm trong vùng bắt lỗi; đo metric tỉ lệ retry; retry nằm ngoài `@Transactional`.
5. Thiếu index → Seq Scan → SIRead lock cấp relation → mọi lần ghi của transaction serializable khác vào bảng đều tạo cạnh rw → nhiều mẫu nguy hiểm giả → abort. Lab `[5a]`/`[5b]` chứng minh với ca `1` và ca `2000`.
</details>
