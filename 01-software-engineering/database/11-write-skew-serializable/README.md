---
id: DB-11
title: "Write skew & SERIALIZABLE (SSI)"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-10]
related_lessons: [DB-08, DB-10, DB-12]
related_existing: [01-software-engineering/concept-decisions/pessimistic-vs-optimistic-lock.md, 01-software-engineering/notes/transaction-boundary.md]
last_updated: 2026-12-07
---

# DB-11 · Write skew & SERIALIZABLE (SSI)

> **TL;DR** — *Write skew* xảy ra khi hai transaction **đọc chung một tập dữ liệu, mỗi bên ghi một dòng khác nhau**, và tổng hợp hai lần ghi phá một invariant mà mỗi bên đã tự kiểm tra là đúng. `REPEATABLE READ` của PostgreSQL (Snapshot Isolation) **không chặn được** vì nó chỉ phát hiện xung đột *ghi–ghi trên cùng một dòng*; ở đây không có dòng nào bị ghi hai lần. `SERIALIZABLE` của PG dùng **SSI**: ghi lại "dấu vết đọc" (SIRead lock — không chặn ai), dựng đồ thị phụ thuộc *rw-antidependency*, và khi thấy cấu trúc nguy hiểm thì **abort một transaction với `SQLSTATE 40001`**. Ứng dụng **bắt buộc** có vòng retry nằm *ngoài* transaction. Lab đo được: `REPEATABLE READ` để lọt `701` lần vi phạm invariant trên `8.000` thao tác; `SERIALIZABLE` + retry: `0` vi phạm, đổi lại `3.249` lần retry khi dữ liệu nóng.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals (PostgreSQL) |
| **Tiên quyết** | [DB-10](../10-isolation-levels-anomalies/README.md) |

**Phạm vi bắt buộc**
- write skew (bài toán bác sĩ trực)
- SSI của PG
- serialization failure & retry
- chi phí

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao REPEATABLE READ không chặn write skew?
- Ứng dụng phải làm gì khi gặp serialization failure?

**Ý tưởng lab / demo**
- Tái hiện write skew rồi sửa bằng SERIALIZABLE + retry hoặc FOR UPDATE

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

Bệnh viện có quy định: **mỗi ca trực luôn phải có ít nhất 1 bác sĩ**. Màn hình "Xin nghỉ" làm đúng như mọi người vẫn viết:

```sql
BEGIN;
SELECT count(*) FROM on_call WHERE shift_id = 1 AND on_duty;   -- thấy 2
-- 2 ≥ 2 → được nghỉ
UPDATE on_call SET on_duty = false WHERE shift_id = 1 AND doctor = 'alice';
COMMIT;
```

Alice và Bob bấm nút cách nhau `30ms`. Cả hai đều thấy `2`, cả hai đều được nghỉ, cả hai `COMMIT` thành công — **ca trực còn 0 người**. Không exception, không log lỗi. Bạn nâng lên `REPEATABLE READ` (vì [DB-10](../10-isolation-levels-anomalies/README.md) dạy nó chặn Lost Update) — kết quả vẫn y hệt.

Cùng hình dạng lỗi này xuất hiện ở khắp nơi trong hệ thống doanh nghiệp:

| Nghiệp vụ | Đọc gì | Ghi gì | Invariant bị phá |
| :--- | :--- | :--- | :--- |
| Đặt phòng họp | các booking chồng giờ | INSERT booking mới | 2 booking trùng giờ cùng phòng |
| Hạn mức chi tiêu | tổng chi trong tháng | INSERT giao dịch mới | tổng vượt hạn mức |
| Username duy nhất (không có UNIQUE) | `WHERE username = ?` | INSERT user | 2 user trùng tên |
| Phê duyệt 2 cấp | trạng thái của đơn khác | UPDATE đơn của mình | 2 đơn loại trừ nhau cùng được duyệt |
| Tài khoản chung (vợ/chồng) | tổng số dư 2 tài khoản | rút tiền ở tài khoản *của mình* | tổng số dư âm |

Trong lab, với 8 thread × 1.000 thao tác trên 4 ca "nóng", `REPEATABLE READ` để lọt **`701` lần** một ca không còn ai trực. Đó không phải lỗi hiếm — đó là lỗi chắc chắn xảy ra khi tải đủ cao.

**Nếu không hiểu bài này**, bạn sẽ: (1) tin rằng "đã dùng transaction" là đủ an toàn; (2) bật `SERIALIZABLE` nhưng không viết retry → người dùng nhận lỗi 500 ngẫu nhiên; (3) viết retry *bên trong* transaction → `25P02 current transaction is aborted`; (4) bật `SERIALIZABLE` trên bảng không có index → tỉ lệ abort tăng vọt vì false positive.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: hai người kiểm kê cùng một tấm ảnh.** Alice và Bob mỗi người cầm một *bản photo* của bảng phân ca (snapshot). Mỗi người nhìn bản photo của mình, thấy "có 2 người trực", rồi gạch tên *chính mình* trên **bảng gốc**. Không ai gạch trùng chỗ người kia gạch → không có xung đột "ghi đè" nào để phát hiện. Nhưng quyết định của mỗi người dựa trên một tấm ảnh **đã lỗi thời** so với việc người kia vừa làm.

- **Snapshot Isolation (`REPEATABLE READ`)** chỉ kiểm tra: *"có ai gạch đúng ô tôi định gạch không?"* (first-updater-wins). Write skew lọt qua vì hai ô khác nhau.
- **SSI (`SERIALIZABLE`)** kiểm tra thêm: *"có ai vừa gạch một ô mà tôi đã **nhìn** để ra quyết định không?"* Để làm được, nó phải nhớ mỗi transaction đã *nhìn* những gì — đó là **SIRead lock**.

```mermaid
sequenceDiagram
    autonumber
    participant A as T1 (Alice)
    participant DB as on_call (shift 1: alice=ON, bob=ON)
    participant B as T2 (Bob)
    A->>DB: SELECT count(*) ... on_duty → 2 (snapshot S1)
    B->>DB: SELECT count(*) ... on_duty → 2 (snapshot S2)
    A->>DB: UPDATE alice → OFF   (dòng A)
    B->>DB: UPDATE bob → OFF     (dòng B ≠ dòng A → không chờ lock)
    A->>DB: COMMIT ✅
    alt REPEATABLE READ (Snapshot Isolation)
        B->>DB: COMMIT ✅
        Note over DB: count = 0 → invariant bị phá, không ai báo lỗi
    else SERIALIZABLE (SSI)
        B->>DB: COMMIT ❌ 40001
        Note over DB: count = 1 → app retry T2 → đọc lại thấy 1 → từ chối
    end
```

**Chỗ ẩn dụ không còn đúng:**
1. SIRead lock **không phải lock** theo nghĩa thông thường — nó không bao giờ làm ai phải chờ. Nó chỉ là sổ ghi chép để phát hiện xung đột *sau đó*.
2. SSI không đợi đến khi invariant thực sự bị phá mới abort. Nó abort khi thấy **cấu trúc phụ thuộc có thể** dẫn tới một lịch không tuần tự hóa được — kể cả khi về logic nghiệp vụ không có gì sai (false positive, §3.5).
3. Không phải lúc nào transaction *sau* cũng là bên bị abort; PG chọn nạn nhân theo quy tắc riêng (§3.4).

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Write skew là gì, chính xác?

Theo phân loại của Berenson et al. (*A Critique of ANSI SQL Isolation Levels*, 1995), write skew (ký hiệu **A5B**) là lịch:

```text
r1[x] ... r2[y] ... w1[y] ... w2[x] ... (c1 và c2 đều commit)
```

T1 đọc `x`, T2 đọc `y`, rồi mỗi bên **ghi vào thứ bên kia đã đọc**. Trong bài toán bác sĩ, "đọc" là `count(*)` trên *cả hai dòng*, "ghi" là mỗi người sửa dòng *của mình*. Không tồn tại thứ tự tuần tự nào (T1 rồi T2, hoặc T2 rồi T1) cho ra kết quả "cả hai cùng được nghỉ" — vì nếu chạy tuần tự, người thứ hai sẽ thấy `count = 1` và bị từ chối. Đó là định nghĩa của một lịch **không serializable**.

So sánh với Lost Update (DB-10): Lost Update là hai transaction **ghi cùng một dòng**. Write skew là hai transaction **ghi hai dòng khác nhau**, ràng buộc với nhau bởi một *điều kiện đọc*.

### 3.2 Vì sao `REPEATABLE READ` không chặn được? (Câu hỏi sâu #1)

`REPEATABLE READ` trong PG là Snapshot Isolation ([DB-08](../08-mvcc/README.md), [DB-10](../10-isolation-levels-anomalies/README.md)). Cơ chế phát hiện xung đột duy nhất của nó nằm ở **lúc ghi**:

1. Khi T2 `UPDATE` một dòng, PG tìm phiên bản dòng mà snapshot của T2 thấy được.
2. Nếu phiên bản đó **đã bị một transaction khác (commit sau khi T2 chụp snapshot) sửa hoặc xóa** → `ERROR: could not serialize access due to concurrent update` (40001). Đây là luật *first-updater-wins*.
3. Nếu không → ghi bình thường.

Trong write skew, T2 sửa dòng `bob`. Dòng `bob` **không ai khác sửa** → bước 2 không kích hoạt. Snapshot Isolation **hoàn toàn không theo dõi việc đọc**: nó không biết T2 đã đọc dòng `alice` và quyết định dựa trên giá trị cũ của dòng đó. Thông tin cần để phát hiện write skew — *"T2 đã đọc thứ mà T1 ghi"* — đơn giản là không được lưu ở đâu cả.

Lab `[1]` xác nhận: `REPEATABLE READ`, cùng 1 ca → `Outcome[onDutyLeft=0, tx1State=OK, tx2State=OK]`.

> Điều này cũng giải thích vì sao `REPEATABLE READ` vẫn ném `40001` trong workload ở lab `[6]` (`retries=1425`): đó là các lần hai thread sửa **cùng một dòng** (cùng bác sĩ, cùng ca) — first-updater-wins. Nó bảo vệ được Lost Update nhưng `violations=701` cho thấy write skew vẫn lọt.

### 3.3 SSI: theo dõi việc đọc bằng SIRead lock

PostgreSQL 9.1 triển khai `SERIALIZABLE` bằng **Serializable Snapshot Isolation** (thuật toán của Cahill, Röhm, Fekete — SIGMOD 2008; triển khai trong PG được mô tả bởi Ports & Grittner, VLDB 2012). Ý tưởng: giữ nguyên Snapshot Isolation (đọc không chặn ghi, ghi không chặn đọc), **cộng thêm** một bộ phát hiện phụ thuộc.

**Bước 1 — Ghi dấu vết đọc.** Mỗi lần transaction `SERIALIZABLE` đọc dữ liệu, PG ghi một **predicate lock** chế độ `SIReadLock` vào bảng khóa trong shared memory. Độ mịn tùy theo cách đọc:

| Cách đọc | SIRead lock được ghi | Lab `[5]` quan sát được |
| :--- | :--- | :--- |
| Seq Scan | **cả relation** (bảng) | `{relation:on_call=1}` |
| Index Scan | **page của index** đã đi qua + **tuple** heap đã trả về | `{page:on_call_shift_idx=1, tuple:on_call=2}` |
| Bitmap Heap Scan | page hoặc tuple heap tùy bitmap exact/lossy | — |

Khóa trên *page của index* là cách PG bảo vệ một **khoảng giá trị** (predicate): một transaction khác chèn dòng mới có `shift_id = 1` sẽ phải ghi vào đúng page index đó → bị phát hiện. Đây cũng là cách SSI chặn phantom ở mức serializable.

**Bước 2 — Khi ghi, tìm ai đã đọc.** Khi T1 ghi (UPDATE/DELETE/INSERT) một tuple, PG kiểm tra: có transaction serializable nào đang giữ SIRead lock phủ lên tuple/page/relation này không? Nếu T2 đã đọc thứ T1 vừa ghi, mà T2 không thấy được bản ghi của T1 (do snapshot), ta có cạnh **rw-antidependency `T2 →rw T1`**: *"T2 đọc phiên bản cũ của thứ T1 ghi → về mặt logic, T2 phải đứng TRƯỚC T1 trong thứ tự tuần tự."*

Ngược lại, khi đọc mà gặp phiên bản do một transaction serializable đồng thời ghi (vô hình với snapshot), PG cũng ghi lại cạnh tương ứng.

**Bước 3 — Tìm cấu trúc nguy hiểm.** Lý thuyết của Fekete et al. (2005) chứng minh: mọi chu trình trong đồ thị phụ thuộc dưới Snapshot Isolation đều chứa **hai cạnh rw liên tiếp**:

```mermaid
flowchart LR
    Tin["T_in"] -- "rw" --> Pivot["T_pivot"]
    Pivot -- "rw" --> Tout["T_out"]
    Tout -. "(có thể) wr / ww / rw ... khép vòng" .-> Tin
    style Pivot fill:#ffd6d6,stroke:#c00
```

Transaction ở giữa gọi là **pivot**. PG không dựng toàn bộ đồ thị để tìm chu trình (quá đắt). Nó chỉ tìm **mẫu `T_in →rw T_pivot →rw T_out`** với điều kiện `T_out` commit trước — đây là điều kiện *cần* của một chu trình. Thấy mẫu → abort một transaction.

Trong bài toán bác sĩ, `T_in` và `T_out` là cùng một transaction:
- T1 đọc dòng bob, T2 ghi dòng bob → `T1 →rw T2`
- T2 đọc dòng alice, T1 ghi dòng alice → `T2 →rw T1`
- Chu trình độ dài 2: T1 ⇄ T2, mỗi bên là pivot của bên kia.

Thông báo thực tế từ lab `[2]`:

```text
ERROR: could not serialize access due to read/write dependencies among transactions
  Detail: Reason code: Canceled on identification as a pivot, during commit attempt.
  Hint: The transaction might succeed if retried.
```

Hai điểm cần đọc ra từ thông báo này:
- **"read/write dependencies"** — khác hẳn thông báo của `REPEATABLE READ` (*"due to concurrent update"*). Nhìn log là biết đang gặp loại xung đột nào.
- **"during commit attempt"** — lỗi nổ ra ở `COMMIT`, không phải ở `UPDATE`. Code nào `commit()` mà không nằm trong `try` của vòng retry sẽ để lọt lỗi.

### 3.4 Ai bị abort, và khi nào?

PG cố tránh abort một transaction đã chạy rất lâu nếu có lựa chọn rẻ hơn, và tuân theo nguyên tắc **"safe retry"**: transaction bị abort phải là transaction mà *khi chạy lại ngay* sẽ không gặp lại đúng xung đột đó (vì bên kia đã commit). Do đó, thường bên commit **trước** thắng, bên còn lại (pivot hoặc T_in) bị abort — có thể ngay ở câu đọc/ghi, có thể ở `COMMIT`.

Các thời điểm có thể nhận `40001` trong `SERIALIZABLE`:

| Thời điểm | Ví dụ |
| :--- | :--- |
| Câu `SELECT` | Đọc phải dữ liệu mà transaction đồng thời đã ghi và đã commit, tạo thành mẫu nguy hiểm |
| Câu `UPDATE`/`DELETE` | Như `REPEATABLE READ`: dòng đã bị sửa sau snapshot (first-updater-wins), *hoặc* tạo mẫu rw nguy hiểm |
| `COMMIT` | Kiểm tra cuối cùng phát hiện mình là pivot (lab `[2]`) |

**Hệ quả quan trọng:** trong `SERIALIZABLE`, *mọi dữ liệu bạn đọc chỉ đáng tin sau khi `COMMIT` thành công* — kể cả transaction chỉ đọc. Một báo cáo đọc 5 bảng rồi in ra giữa chừng có thể đang in dữ liệu "không tồn tại trong bất kỳ thứ tự tuần tự nào". Ngoại lệ duy nhất: `SERIALIZABLE READ ONLY DEFERRABLE` (§3.6).

### 3.5 False positive: khi SSI abort oan

SSI là thuật toán **bảo thủ**: nó được phép abort những transaction thực ra vẫn tuần tự hóa được, miễn là không bao giờ để lọt một lịch sai. Ba nguồn false positive chính:

1. **Khóa thô do Seq Scan.** Lab `[5a]`: bảng 4.000 dòng không có index, T1 làm việc với ca `1`, T2 với ca `2000` — về logic **không liên quan gì nhau**. Nhưng Seq Scan đặt SIRead lock trên **cả bảng**, nên mọi lần ghi của bên kia đều "đụng" vùng đã đọc → `tx2State=40001`. Thêm `CREATE INDEX ON on_call(shift_id)` (lab `[5b]`) → SIRead lock co lại còn 1 page index + 2 tuple → cả hai `COMMIT` được.
2. **Lock promotion.** Để giới hạn bộ nhớ dùng chung, PG gộp nhiều khóa mịn thành khóa thô: nhiều tuple trên một page → khóa page (`max_pred_locks_per_page`, mặc định `2`); nhiều page trong một relation → khóa relation (`max_pred_locks_per_relation`, mặc định `-2` nghĩa là `max_pred_locks_per_transaction / 2`); tổng số khóa mỗi transaction tính theo `max_pred_locks_per_transaction` (mặc định `64`). Transaction đọc nhiều → khóa bị nâng cấp → false positive tăng.
3. **Mẫu rw nguy hiểm nhưng không thành chu trình.** PG chỉ kiểm tra mẫu hai cạnh, không kiểm tra cạnh khép vòng → có những lịch thực ra hợp lệ vẫn bị abort.

### 3.6 Chi phí của `SERIALIZABLE`

Chi phí đến từ 4 nguồn, xếp theo mức độ thường gặp trong thực tế:

| Nguồn chi phí | Cơ chế | Lab đo được |
| :--- | :--- | :--- |
| **Retry** (lớn nhất) | Mỗi lần abort = toàn bộ công việc của transaction bị vứt + chạy lại | 4 ca nóng: `3.249` retry / `8.000` op; thông lượng `2.009 op/s` so với `5.952 op/s` của `FOR UPDATE` (~**3×** chậm hơn) |
| False positive | Abort oan do khóa thô | Không index: 2 ca không liên quan vẫn `40001` |
| Bộ nhớ dùng chung | SIRead lock phải giữ **sau khi commit** cho tới khi mọi transaction chồng lấn kết thúc | Một transaction dài (hoặc *idle in transaction*) làm SIRead lock của hàng nghìn tx khác không được dọn |
| CPU kiểm tra xung đột | Mỗi lần đọc/ghi phải tra bảng predicate lock | Khi dữ liệu không nóng (200 ca): `6.385 op/s` vs `7.005 op/s` của `FOR UPDATE` (~9%) |

> Số đo trên máy `i5-11400H / 16 GB / Windows 11`, embedded PostgreSQL 14.15, 8 thread, mỗi thread giữ 1 connection. Xu hướng mới là điều cần nhớ: **khi contention thấp, `SERIALIZABLE` rẻ gần như `READ COMMITTED`; khi contention cao, chi phí bị chi phối bởi tỉ lệ retry.**

**Tối ưu theo khuyến nghị của PG Docs (mục *Serializable Isolation Level*):**
- Khai báo `READ ONLY` khi transaction không ghi — PG có thể bỏ theo dõi sớm.
- Báo cáo dài: `BEGIN ISOLATION LEVEL SERIALIZABLE, READ ONLY, DEFERRABLE` — PG **chờ** đến khi lấy được một *safe snapshot* rồi chạy mà **không cần SIRead lock và không bao giờ bị 40001**.
- Giới hạn số connection đồng thời (pool nhỏ — xem [DB-14](../14-connection-pool-sizing/README.md)): ít transaction chồng lấn → ít cạnh rw.
- Transaction ngắn, không để *idle in transaction*.
- Có index phù hợp → tránh Seq Scan → khóa mịn.
- Có thể bỏ những `SELECT ... FOR UPDATE` vốn chỉ để chống anomaly — SSI đã lo phần đó.

### 3.7 Phải bật `SERIALIZABLE` cho **tất cả** transaction liên quan

Cam kết của SSI chỉ áp dụng giữa các transaction **cùng chạy `SERIALIZABLE`**. Một transaction `READ COMMITTED` ghi vào bảng không để lại dấu vết đọc và không bị kiểm tra như một transaction serializable. Nếu màn hình "Xin nghỉ" chạy `SERIALIZABLE` nhưng job batch "Đổi ca" chạy `READ COMMITTED`, write skew giữa hai luồng đó vẫn lọt.

Thêm một giới hạn: **hot standby không hỗ trợ `SERIALIZABLE`** — transaction serializable trên replica bị từ chối; phải dùng `REPEATABLE READ` trên replica (và chấp nhận đọc dữ liệu có thể không serializable).

### 3.8 Ứng dụng phải làm gì khi gặp serialization failure? (Câu hỏi sâu #2)

Đây là **hợp đồng** giữa ứng dụng và DB khi chọn `SERIALIZABLE`: *DB được quyền từ chối bất kỳ transaction nào; ứng dụng phải chạy lại nó từ đầu.* Một vòng retry đúng phải thỏa cả 7 điều:

1. **Retry toàn bộ transaction, từ `BEGIN`.** Không retry câu lệnh lẻ. Sau lỗi, transaction đang ở trạng thái aborted: mọi câu tiếp theo trả `25P02 current transaction is aborted, commands ignored until end of transaction block`.
2. **`ROLLBACK` trước khi thử lại** (hoặc trả connection về pool để pool rollback).
3. **Đọc lại mọi dữ liệu trong lần thử mới.** Không cache kết quả `SELECT` từ lần trước — chính những dữ liệu đó là nguyên nhân bị abort.
4. **Chỉ retry lỗi tạm thời:** `40001` (serialization_failure) và `40P01` (deadlock_detected). PG Docs còn khuyên cân nhắc retry `23505` (unique violation) và `23P01` (exclusion violation) khi chúng có thể là hệ quả của xung đột đồng thời. Không retry `23502`, `22012`, lỗi cú pháp...
5. **Giới hạn số lần** (ví dụ 5–10) và **backoff có jitter** để các transaction xung đột không va nhau lần nữa đúng cùng thời điểm.
6. **Không có side effect ngoài DB bên trong khối được retry** — gửi email, gọi API thanh toán, publish Kafka phải để sau `COMMIT` thành công (hoặc dùng outbox — sẽ học ở Q4).
7. **`COMMIT` nằm trong vùng bắt lỗi** — lab `[2]` cho thấy lỗi nổ ra *ở commit*.

Và ở tầng vận hành: **đo tỉ lệ retry** (metric `tx_retries_total{reason="40001"}`). Retry tăng đột biến là dấu hiệu contention hoặc thiếu index, không phải chuyện để im lặng nuốt.

---

## 4. Code minh họa

### 4.1 Sai và đúng

```java
// ❌ SAI 1: REPEATABLE READ "cho chắc" — vẫn write skew (lab [1])
conn.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
int onDuty = count(conn, shiftId);           // 2
if (onDuty >= 2) goOff(conn, shiftId, me);   // cả hai cùng vào đây
conn.commit();                               // cả hai cùng thành công

// ❌ SAI 2: bật SERIALIZABLE nhưng retry BÊN TRONG transaction
conn.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
for (int i = 0; i < 3; i++) {
    try { doLeave(conn); conn.commit(); break; }
    catch (SQLException e) { /* không rollback → lần sau: 25P02 */ }
}

// ✅ ĐÚNG A: SERIALIZABLE + retry ngoài transaction (lab: WriteSkewLab.inTx)
for (int attempt = 1; ; attempt++) {
    try {
        boolean off = doLeave(conn);   // đọc lại từ đầu mỗi lần
        conn.commit();                 // 40001 có thể nổ ở đây
        return off;
    } catch (SQLException e) {
        conn.rollback();
        if (!"40001".equals(e.getSQLState()) && !"40P01".equals(e.getSQLState())
                || attempt >= MAX_ATTEMPTS) throw e;
        sleepWithJitter(attempt);
    }
}

// ✅ ĐÚNG B: READ COMMITTED + khóa TẤT CẢ dòng tham gia vào điều kiện, theo thứ tự cố định
// (không dùng được count(*) ... FOR UPDATE vì aggregate; lấy dòng ra rồi đếm)
SELECT on_duty FROM on_call WHERE shift_id = ? ORDER BY id FOR UPDATE;

// ✅ ĐÚNG C: "materialize the conflict" — khóa 1 dòng cha đại diện cho cả nhóm
SELECT id FROM shifts WHERE id = ? FOR UPDATE;   -- READ COMMITTED (xem bẫy #4 ở §7)
```

Ba cách đúng chọn thế nào: xem §6. Code đầy đủ: [`WriteSkewLab.java`](./lab/src/main/java/lab/database/ssi/WriteSkewLab.java).

### 4.2 Khi nào **không** cần các cách trên: để DB tự giữ invariant

Nếu invariant diễn đạt được bằng constraint, đó luôn là lựa chọn tốt nhất — không phụ thuộc isolation level, không cần retry logic riêng:

```sql
-- Username duy nhất: UNIQUE thay vì "SELECT rồi INSERT"
CREATE UNIQUE INDEX ON users (lower(username));

-- Phòng họp không trùng giờ: exclusion constraint (cần extension btree_gist cho cột room_id)
CREATE EXTENSION IF NOT EXISTS btree_gist;
ALTER TABLE booking ADD CONSTRAINT no_overlap
    EXCLUDE USING gist (room_id WITH =, during WITH &&);
```

Bài toán bác sĩ trực ("ít nhất 1 người") **không** diễn đạt được bằng constraint thông thường — đó là lý do nó là ví dụ kinh điển.

### 4.3 Legacy corner (Java 7 / JBoss AS 7 / JDBC thuần)

- **Java 7 không có lambda** → viết retry template bằng anonymous class. Lời giải đầy đủ, compile được và có test: [`LegacyRetryTemplate.java`](./lab/solutions/lab/database/ssi/solutions/LegacyRetryTemplate.java).
- **Transaction do container quản lý (CMT/JTA):** với EJB `@TransactionAttribute(REQUIRED)`, retry **không thể** nằm trong method đó — transaction được tạo bởi container quanh method. Retry phải ở *caller* (một bean khác) gọi lại method có `REQUIRES_NEW`, hoặc dùng interceptor. Bắt `EJBTransactionRolledbackException` rồi lấy SQLException gốc qua chuỗi `getCause()` để đọc SQLSTATE.
- **Driver cũ bọc lỗi:** một số datasource wrapper của JBoss (IronJacamar) ném `SQLException` bọc ngoài; luôn duyệt `getCause()`/`getNextException()` để tìm SQLSTATE thật — `LegacyRetryTemplate.isTransient` làm điều đó.
- **Nếu DB là DB2/Oracle:** Oracle `SERIALIZABLE` là Snapshot Isolation (giống PG `REPEATABLE READ`) → **vẫn bị write skew**, lỗi tương ứng là `ORA-08177`. DB2 `RR` dùng khóa đọc (2PL) → không write skew nhưng chặn nhau và deadlock nhiều hơn. Cùng chữ "serializable", ba cơ chế khác nhau.

---

## 5. Quan sát & đo đạc

**Xem dấu vết đọc của SSI:**

```sql
SELECT pid, locktype, relation::regclass, page, tuple, mode
FROM pg_locks
WHERE mode = 'SIReadLock'
ORDER BY pid, locktype;
```

Đọc kết quả: nhiều dòng `locktype = relation` nghĩa là đang có Seq Scan hoặc lock promotion → nguy cơ false positive cao → kiểm tra index và `EXPLAIN`.

**Đếm số lần abort do serialization ở cấp DB (PG 14+ có thêm view; mọi phiên bản đều có log):**

```sql
-- Mỗi lần 40001 đều được ghi vào server log ở mức ERROR; đếm theo thông điệp:
--   grep -c "could not serialize access" postgresql-*.log
-- Số rollback tổng thể theo database:
SELECT datname, xact_commit, xact_rollback,
       round(100.0 * xact_rollback / nullif(xact_commit + xact_rollback, 0), 2) AS rollback_pct
FROM pg_stat_database WHERE datname = current_database();
```

**Kiểm tra isolation level đang chạy:**

```sql
SHOW default_transaction_isolation;   -- mặc định 'read committed'
SHOW transaction_isolation;           -- của transaction hiện tại
```

**Output thực đo của lab** (`mvn -o -B verify exec:java`, PG 14.15):

```text
[1] REPEATABLE READ, same shift    : Outcome[onDutyLeft=0, tx1State=OK, tx2State=OK]
[2] SERIALIZABLE, same shift       : Outcome[onDutyLeft=1, tx1State=OK, tx2State=40001]
[3] READ COMMITTED + FOR UPDATE    : Outcome[onDutyLeft=1, tx1State=OK, tx2State=REFUSED(seen=1)]
[4] SERIALIZABLE + retry (2 threads): RetryOutcome[onDutyLeft=1, wentOff=1, refused=1, retries=1]
[5a] Plan NO index   : Seq Scan  → SIRead locks {relation:on_call=1}           → 2 ca khác nhau: 40001
[5b] Plan WITH index : Index Scan→ SIRead locks {page:on_call_shift_idx=1, tuple:on_call=2} → OK/OK
[6] 8 threads x 1000 ops:
    REPEATABLE_READ_UNSAFE     shifts=4    4622 ops/s retries=1425 violations=701
    SERIALIZABLE_RETRY         shifts=4    2009 ops/s retries=3249 violations=0
    READ_COMMITTED_FOR_UPDATE  shifts=4    5952 ops/s retries=0    violations=0
    REPEATABLE_READ_UNSAFE     shifts=200  6483 ops/s retries=52   violations=37
    SERIALIZABLE_RETRY         shifts=200  6385 ops/s retries=237  violations=0
    READ_COMMITTED_FOR_UPDATE  shifts=200  7005 ops/s retries=0    violations=0
```

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| **Constraint** (UNIQUE, EXCLUDE, CHECK, FK) | Đúng tuyệt đối, không phụ thuộc code, không retry logic riêng | Chỉ diễn đạt được một số loại invariant | Luôn ưu tiên đầu tiên nếu diễn đạt được |
| **`SERIALIZABLE` + retry** | Đúng *mọi* anomaly mà không phải phân tích từng chỗ; code nghiệp vụ không đổi; không deadlock do khóa đọc | Bắt buộc retry framework; tốn khi contention cao (lab: ~3× chậm hơn); false positive khi thiếu index; không dùng trên replica | Nhiều invariant phức tạp, khó liệt kê hết chỗ cần khóa; contention thấp–vừa |
| **`READ COMMITTED` + `FOR UPDATE` các dòng tham gia điều kiện** | Không abort; nhanh nhất khi contention cao (lab: `5.952 op/s`) | Phải biết *chính xác* dòng nào cần khóa; không chặn được dòng **chưa tồn tại** (INSERT mới); nguy cơ deadlock nếu không khóa theo thứ tự | Tập dòng tham gia điều kiện cố định và đã tồn tại |
| **Materialize conflict** (khóa dòng cha) | Chặn được cả trường hợp INSERT dòng mới; dễ hiểu | Thêm bảng/dòng "giả"; tuần tự hóa *toàn bộ nhóm* → giảm song song | Đặt phòng, hạn mức theo tháng — điều kiện là "không tồn tại dòng nào..." |
| **`REPEATABLE READ`** | Snapshot nhất quán cho báo cáo; chặn Lost Update | **Không chặn write skew** | Đọc nhất quán nhiều query; không có invariant liên-dòng |

**Khi nào KHÔNG nên dùng `SERIALIZABLE`:**
- Có một dòng cực nóng (ví dụ bộ đếm toàn cục) — tỉ lệ abort sẽ rất cao; dùng atomic `UPDATE ... SET x = x + 1`.
- Transaction có side effect ngoài DB không thể tách ra sau commit.
- Ứng dụng chạy trên replica cho phần đọc.
- Team chưa có retry framework và không thể thêm — `SERIALIZABLE` không retry tệ hơn `READ COMMITTED` có khóa đúng chỗ.

---

## 7. Cạm bẫy production

1. **Bật `SERIALIZABLE` mà không retry** — triệu chứng: lỗi 500 lác đác với message *"could not serialize access"*, tăng theo tải. Nguyên nhân: coi 40001 như lỗi hệ thống. Cách tránh: retry framework dùng chung, metric đếm retry, alert khi tỉ lệ > ngưỡng.
2. **Retry trong transaction** — triệu chứng: sau lỗi đầu tiên là chuỗi `25P02 current transaction is aborted`. Nguyên nhân: không rollback, vòng lặp nằm trong ranh giới transaction (`@Transactional` bao ngoài vòng retry). Cách tránh: retry ở tầng bao ngoài `@Transactional`/method EJB.
3. **Seq Scan biến SSI thành khóa bảng** — triệu chứng: tỉ lệ 40001 cao bất thường dù các request đụng dữ liệu khác nhau. Nguyên nhân: SIRead lock cấp relation (lab `[5a]`). Cách tránh: `EXPLAIN` các query trong transaction serializable, thêm index; theo dõi `pg_locks` có nhiều `relation` SIReadLock.
4. **"Materialize conflict" dưới `REPEATABLE READ` mà chỉ khóa, không sửa dòng cha** — triệu chứng: vẫn write skew dù đã `FOR UPDATE` dòng cha. Nguyên nhân: snapshot của T2 chụp ở câu `FOR UPDATE` *trước khi chờ*; sau khi được nhả, các câu đếm vẫn dùng snapshot cũ. Lab lời giải chứng minh: `RR + chỉ khóa` → `OFF, OFF, 0`; `RR + sửa dòng cha` → `OFF, 40001, 1`; `RC + chỉ khóa` → `OFF, REFUSED, 1`. Cách tránh: dùng `READ COMMITTED`, hoặc `UPDATE` dòng cha (ví dụ tăng `version`).
5. **`FOR UPDATE` nhiều dòng không có `ORDER BY`** — triệu chứng: deadlock `40P01` và thông lượng sụp. Trong lần chạy đầu của lab (chưa có `ORDER BY id`), chế độ `READ_COMMITTED_FOR_UPDATE` trên 4 ca nóng chỉ đạt `143 op/s` với `82` deadlock — mỗi deadlock tốn `deadlock_timeout = 1s` mới bị phát hiện. Thêm `ORDER BY id` → `5.952 op/s`, `0` deadlock. Cách tránh: luôn khóa nhiều dòng theo thứ tự xác định (học sâu ở [DB-12](../12-row-locks-skip-locked/README.md)).
6. **Trộn isolation level** — triệu chứng: đã bật `SERIALIZABLE` cho API nhưng invariant vẫn bị phá. Nguyên nhân: một job/batch khác ghi cùng bảng ở `READ COMMITTED`. Cách tránh: đặt `default_transaction_isolation` ở cấp database/role cho các bảng có invariant, hoặc rà soát mọi đường ghi.
7. **Transaction dài / idle in transaction dưới `SERIALIZABLE`** — triệu chứng: shared memory predicate lock đầy (`out of shared memory`, gợi ý tăng `max_pred_locks_per_transaction`), false positive tăng. Nguyên nhân: SIRead lock của các transaction đã commit phải giữ tới khi transaction chồng lấn cũ nhất kết thúc. Cách tránh: `idle_in_transaction_session_timeout`, transaction ngắn, báo cáo dài dùng `READ ONLY DEFERRABLE`.

---

## 8. Liên hệ thực tế công việc

- **Tuần này:** tìm trong codebase mọi chỗ có mẫu *"SELECT count/exists → if → INSERT/UPDATE"* (grep `SELECT COUNT`, `exists`, `if (list.isEmpty())` ngay trước `insert`). Với mỗi chỗ, trả lời: invariant là gì? Có constraint nào giữ nó chưa? Hai request đồng thời có phá được không?
- Với hệ thống JDBC thuần, cách ít xâm lấn nhất thường là **constraint** (UNIQUE/partial unique index) hoặc **khóa dòng cha** dưới `READ COMMITTED` — không cần đổi isolation level toàn hệ thống.
- Nếu muốn thử `SERIALIZABLE` cho một luồng nghiệp vụ, đưa `LegacyRetryTemplate` vào và đo tỉ lệ retry trên môi trường test có tải trước khi bật production.
- Ghi lại các invariant liên-dòng đã tìm được vào `my-notes.md` — đó là đầu vào tốt cho concept decision [CD-01](../../concept-decisions/isolation-level-choice.md).

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Đáp án gợi ý trong [solutions.md](./solutions.md#self-check-từ-readme-9--đáp-án-gợi-ý).

1. Vẽ lịch thực thi của write skew trong bài toán bác sĩ trực. Vì sao first-updater-wins của `REPEATABLE READ` không kích hoạt?
2. SIRead lock là gì? Vì sao nó không làm ai phải chờ, và vì sao nó vẫn phải được giữ sau khi transaction đã commit?
3. "Pivot" là gì? Vì sao PG chỉ tìm mẫu hai cạnh rw thay vì tìm chu trình đầy đủ, và hệ quả của lựa chọn đó?
4. Một vòng retry đúng cho 40001 cần thỏa những điều kiện nào? Kể ít nhất 5.
5. Vì sao thiếu index có thể làm tỉ lệ 40001 tăng mạnh dù các request không liên quan đến nhau?

---

## 10. Cheatsheet 1 trang

| | Lost Update | Write Skew |
| :--- | :--- | :--- |
| Hình dạng | 2 tx **ghi cùng 1 dòng** | 2 tx **đọc chung**, **ghi 2 dòng khác nhau** |
| `READ COMMITTED` | lọt (với read-modify-write ở app) | lọt |
| `REPEATABLE READ` (PG) | chặn — `40001 ... concurrent update` | **lọt** |
| `SERIALIZABLE` (PG) | chặn | chặn — `40001 ... read/write dependencies` |

- SSI = Snapshot Isolation + SIRead lock (dấu vết đọc, không chặn) + phát hiện mẫu `T_in →rw T_pivot →rw T_out`.
- SIRead lock: Seq Scan → **relation**; Index Scan → **page index + tuple**. Thiếu index = false positive.
- Lỗi có thể nổ ở `SELECT`, `UPDATE` hoặc **`COMMIT`**.
- Retry: toàn transaction · rollback trước · đọc lại · chỉ `40001`/`40P01` · giới hạn + jitter · không side effect · commit trong try.
- Thứ tự ưu tiên giải pháp: **constraint** → `FOR UPDATE` đúng dòng (có `ORDER BY`) / khóa dòng cha (`READ COMMITTED`) → `SERIALIZABLE` + retry.
- Báo cáo dài: `SERIALIZABLE READ ONLY DEFERRABLE` — không bao giờ 40001.
- Replica: không có `SERIALIZABLE`.

---

## 11. Tài liệu tham khảo

- [PostgreSQL Docs — 13.2.3 Serializable Isolation Level](https://www.postgresql.org/docs/current/transaction-iso.html#XACT-SERIALIZABLE) — hành vi SSI, khuyến nghị tối ưu, `READ ONLY DEFERRABLE` (§3.3, §3.6).
- [PostgreSQL Docs — Serialization Failure Handling](https://www.postgresql.org/docs/current/mvcc-serialization-failure-handling.html) — mã lỗi nên retry (§3.8).
- [PostgreSQL Docs — Lock Management (`max_pred_locks_per_*`)](https://www.postgresql.org/docs/current/runtime-config-locks.html) — lock promotion (§3.5).
- [PostgreSQL Wiki — SSI](https://wiki.postgresql.org/wiki/SSI) — các ví dụ anomaly kinh điển (bác sĩ trực, read-only anomaly).
- Dan R. K. Ports, Kevin Grittner — [*Serializable Snapshot Isolation in PostgreSQL*](https://arxiv.org/abs/1208.4179), VLDB 2012 — chi tiết triển khai, chọn nạn nhân, safe snapshot (§3.3, §3.4).
- Michael J. Cahill, Uwe Röhm, Alan D. Fekete — *Serializable Isolation for Snapshot Databases*, SIGMOD 2008 — thuật toán gốc.
- Hal Berenson et al. — [*A Critique of ANSI SQL Isolation Levels*](https://www.microsoft.com/en-us/research/publication/a-critique-of-ansi-sql-isolation-levels/), SIGMOD 1995 — định nghĩa A5B write skew (§3.1).
- Martin Kleppmann — *Designing Data-Intensive Applications*, chương 7 — write skew, materializing conflicts (§4, §6).
- Source PG: [`src/backend/storage/lmgr/predicate.c`](https://github.com/postgres/postgres/blob/master/src/backend/storage/lmgr/predicate.c) — comment đầu file mô tả toàn bộ thiết kế.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
