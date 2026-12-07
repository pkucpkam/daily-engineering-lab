---
id: CD-01
title: "Chọn Isolation Level: READ COMMITTED vs REPEATABLE READ vs SERIALIZABLE"
domain: 01-software-engineering/concept-decisions
phase: Y1Q2
kind: decision
status: draft
prerequisites: []
related_lessons: [DB-10, DB-11]
related_existing: []
last_updated: 2026-12-07
---

# CD-01 · Chọn Isolation Level: READ COMMITTED vs REPEATABLE READ vs SERIALIZABLE

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md) và [concept-decision-template](templates/concept-decision-template.md). Danh mục: [CURRICULUM](../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Concept decision |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Concept Decisions |
| **Bài học liên quan** | [DB-10](../database/10-isolation-levels-anomalies/README.md), [DB-11](../database/11-write-skew-serializable/README.md) |

**Phạm vi bắt buộc**
- anomaly từng mức
- chi phí retry
- nghiệp vụ phù hợp
- số liệu benchmark

**Ý tưởng lab / demo**
- Benchmark 3 mức trên nghiệp vụ chuyển tiền

**Tài liệu gốc gợi ý**
- DDIA
- PostgreSQL docs
- HikariCP wiki "About Pool Sizing"

**Gói đầu ra**
- [x] Toàn bộ file này theo [concept-decision-template](templates/concept-decision-template.md)
- [x] Bảng so sánh + Final Decision Rule; ưu tiên số đo từ lab liên quan

---

<!-- Nội dung bắt đầu từ đây -->

> **TL;DR** — Trong PostgreSQL, câu hỏi đúng không phải "chọn mức isolation nào" mà là "**ai giữ bất biến của nghiệp vụ**". `READ COMMITTED` (mặc định) + câu lệnh ghi đúng cách (atomic `UPDATE ... WHERE`, hoặc `FOR UPDATE` theo thứ tự) là lựa chọn nhanh nhất và đủ an toàn cho phần lớn OLTP — benchmark chuyển tiền: **11.667 tx/s** trên 10 tài khoản tranh chấp, tổng tiền không lệch. `SERIALIZABLE` là lựa chọn đúng khi bất biến trải trên **nhiều dòng/điều kiện** mà khó khóa đúng (write skew), đổi lại phải **retry 40001** — chi phí rất thấp khi ít tranh chấp (10.000 tài khoản: 13.302 tx/s, 712 retry) nhưng sụp khi dữ liệu nóng (10 tài khoản: **913 tx/s, 22.055 retry**). Thứ duy nhất **sai** là "đọc → tính ở app → ghi" ở `READ COMMITTED`: tổng tiền lệch `+1.369` sau 4 giây.

## 1. Problem Context

Bài toán xuất hiện ở mọi chỗ có **bất biến nghiệp vụ** mà nhiều transaction đồng thời có thể phá:

- Chuyển tiền: tổng tiền không đổi, số dư không âm.
- Lịch trực: luôn còn ít nhất 1 bác sĩ trực ([DB-11](../database/11-write-skew-serializable/README.md)).
- Đặt chỗ: một phòng/ghế không bị đặt hai lần trong cùng khoảng thời gian.
- Hạn mức: tổng chi trong tháng ≤ ngân sách.

Câu hỏi thường được đặt sai thành "dùng `REPEATABLE READ` hay `SERIALIZABLE` cho an toàn?". Thực tế, mức isolation chỉ là **một** trong bốn cách giữ bất biến: (1) mức isolation, (2) khóa tường minh (`FOR UPDATE`, advisory lock), (3) đẩy logic vào một câu SQL nguyên tử, (4) ràng buộc của DB (`CHECK`, `UNIQUE`, `EXCLUDE`). Quyết định đúng phụ thuộc vào hình dạng bất biến và mức độ tranh chấp.

Quan trọng: hành vi phụ thuộc DB. Bài này nói về **PostgreSQL** (Snapshot Isolation cho `REPEATABLE READ`, SSI cho `SERIALIZABLE`). MySQL InnoDB, Oracle, SQL Server có ngữ nghĩa khác (xem §6).

---

## 2. Options

### Option A: READ COMMITTED (mặc định) + ghi đúng cách
- **Cơ chế:** mỗi **câu lệnh** chụp snapshot mới ([DB-08](../database/08-mvcc/README.md)). `UPDATE` gặp dòng đã bị transaction khác sửa thì **chờ**, rồi đánh giá lại điều kiện `WHERE` trên phiên bản mới nhất (EvalPlanQual) — vì vậy `UPDATE ... SET balance = balance - 100 WHERE balance >= 100` an toàn.
- **Anomaly có thể xảy ra:** non-repeatable read, phantom, **lost update** (khi đọc → tính ở app → ghi), write skew.
- **Ưu:** nhanh nhất, không có lỗi 40001, hành vi dễ đoán, mặc định của mọi framework.
- **Nhược:** người viết code phải *biết* mỗi chỗ ghi cần atomic SQL hay `FOR UPDATE`; dễ sai khi dùng ORM (`entity.setBalance(...)`).

### Option B: REPEATABLE READ (Snapshot Isolation trong PG)
- **Cơ chế:** một snapshot cho **cả transaction**. Ghi vào dòng đã bị transaction khác commit sau snapshot → `40001 could not serialize access due to concurrent update` (first-committer-wins).
- **Chặn:** non-repeatable read, phantom (PG mạnh hơn chuẩn SQL), lost update.
- **Không chặn:** **write skew** — hai transaction đọc cùng tập dữ liệu, ghi vào các dòng *khác nhau* ([DB-11](../database/11-write-skew-serializable/README.md): onDutyLeft = 0).
- **Ưu:** đọc nhất quán cho báo cáo nhiều câu lệnh; chặn lost update mà không cần sửa code ghi.
- **Nhược:** phải retry 40001; vẫn hở write skew.

### Option C: SERIALIZABLE (SSI)
- **Cơ chế:** Snapshot Isolation + theo dõi phụ thuộc đọc–ghi bằng SIRead lock; phát hiện cấu trúc nguy hiểm (pivot) → hủy một transaction bằng `40001`.
- **Chặn:** mọi anomaly — kết quả tương đương *một* thứ tự tuần tự nào đó.
- **Ưu:** bất biến giữ được mà **không cần biết khóa gì**: code đúng nếu chạy một mình thì đúng khi chạy song song. Phù hợp bất biến phức tạp, nhiều dòng.
- **Nhược:** retry bắt buộc (mọi transaction, kể cả chỉ đọc nếu không `READ ONLY DEFERRABLE`); false positive khi không có index (Seq Scan khóa cả relation — DB-11 đo được); chi phí bộ nhớ SIRead lock; sụp dưới tranh chấp cao.

---

## 3. Key Differences

**Benchmark chuyển tiền** — [`TransferBenchmark`](../database/11-write-skew-serializable/lab/src/main/java/lab/database/ssi/TransferBenchmark.java), 8 thread, 4 giây mỗi cấu hình, PostgreSQL 14.15 embedded, Windows, i5-11400H. Bất biến: tổng tiền không đổi, không tài khoản âm.

| Chiến lược | 10 tài khoản (nóng) tx/s | retry | lệch tổng | 10.000 tài khoản (nguội) tx/s | retry | lệch tổng |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| RC · đọc → tính ở app → ghi | 8.727 | 0 | **+1.369 ❌** | 13.263 | 0 | **−272 ❌** |
| RC · atomic `UPDATE ... WHERE balance >= ?` | **11.667** | 0 | 0 | **17.683** | 0 | 0 |
| RC · `SELECT ... ORDER BY id FOR UPDATE` | 6.282 | 0 | 0 | 13.408 | 0 | 0 |
| RR · đọc → tính → ghi + retry | 3.340 | 24.637 | 0 | 13.477 | 127 | 0 |
| SERIALIZABLE · đọc → tính → ghi + retry | 913 | 22.055 | 0 | 13.302 | 712 | 0 |

Đọc bảng:
- **Lost update có thật, kể cả khi ít tranh chấp** (10.000 tài khoản vẫn lệch −272).
- Khi **nguội**, mọi chiến lược đúng có thông lượng gần nhau (13.300–13.500), trừ atomic UPDATE nhanh hơn ~30% vì ít câu lệnh hơn. Chi phí của `SERIALIZABLE` gần như **bằng 0** ở đây.
- Khi **nóng**, khác biệt là cấp số: atomic UPDATE 11.667 vs SERIALIZABLE 913 (**12,8×**). Số retry vượt số commit — mỗi giao dịch thành công tốn trung bình ~7 lần thử.
- `FOR UPDATE` chậm hơn atomic UPDATE vì thêm một round-trip và giữ khóa lâu hơn, nhưng không có retry → latency ổn định hơn RR/SER.

| Tiêu chí | READ COMMITTED + ghi đúng | REPEATABLE READ | SERIALIZABLE |
| :--- | :--- | :--- | :--- |
| Lost update | Chặn nếu dùng atomic/`FOR UPDATE` | Chặn (40001) | Chặn (40001) |
| Write skew | Chặn nếu khóa đúng tập dữ liệu (`FOR UPDATE` trên dòng chung, advisory lock) | **Không chặn** | Chặn |
| Phantom | Có | Không (PG) | Không |
| Cần retry | Không (trừ deadlock 40P01) | Có | Có, kể cả false positive |
| Hiệu năng nóng | Tốt nhất | Kém | Tệ nhất |
| Hiệu năng nguội | Tốt nhất | ≈ RC | ≈ RC |
| Độ phức tạp | Người viết code phải biết khóa gì | Retry wrapper | Retry wrapper + index tốt + `READ ONLY DEFERRABLE` cho báo cáo |
| Rủi ro khi code thay đổi | Cao — câu `SELECT` mới quên `FOR UPDATE` là hở | Trung bình | Thấp — đúng theo mặc định |

---

## 4. Real-world Trade-offs

**Chọn READ COMMITTED + ghi đúng cách khi:**
- Bất biến nằm trên **một dòng** (số dư, tồn kho, bộ đếm) → atomic `UPDATE ... WHERE` hoặc `CHECK (balance >= 0)`.
- Bất biến nằm trên một tập dòng **xác định được trước** (2 tài khoản trong giao dịch) → `FOR UPDATE` theo thứ tự cố định.
- Dữ liệu **nóng** (ít dòng, nhiều người ghi): thông lượng quan trọng, không chấp nhận retry storm.
- Hệ thống dùng nhiều ORM/legacy code không có retry wrapper.

**Chọn REPEATABLE READ khi:**
- Cần **đọc nhất quán nhiều câu lệnh** (báo cáo, export, tính toán tổng hợp) — thường kết hợp `READ ONLY`.
- Muốn chặn lost update ở code ORM "đọc → sửa entity → lưu" mà không sửa từng chỗ — và có retry.
- *Không* dùng nó để bảo vệ bất biến nhiều dòng (write skew lọt).

**Chọn SERIALIZABLE khi:**
- Bất biến trải trên **nhiều dòng hoặc phụ thuộc vào sự vắng mặt** của dòng (không trùng lịch, còn ít nhất 1 người trực, tổng ≤ hạn mức) mà rất khó chỉ ra dòng nào cần khóa.
- Tranh chấp **thấp đến vừa** (dữ liệu phân tán) — chi phí gần như bằng 0.
- Đội ngũ có thể đảm bảo **mọi** đường ghi đều đi qua retry wrapper và có index tốt cho các truy vấn trong transaction.

---

## 5. Production Scenarios

| Nghiệp vụ | Lựa chọn | Lý do |
| :--- | :--- | :--- |
| Trừ tồn kho khi đặt hàng | RC + `UPDATE stock SET qty = qty - ? WHERE id = ? AND qty >= ?` | Bất biến 1 dòng, dữ liệu nóng (sản phẩm hot) |
| Chuyển tiền giữa 2 tài khoản | RC + 2 atomic UPDATE theo thứ tự id (hoặc `FOR UPDATE ORDER BY id`) | Tập dòng biết trước; chống deadlock bằng thứ tự |
| Lịch trực / phân ca ("còn ≥ 1 người") | SERIALIZABLE + retry, **hoặc** RC + `FOR UPDATE` trên dòng "ca" cha (materialize conflict — lời giải `MaterializedConflictSolutionTest` của DB-11) | Write skew |
| Đặt phòng không trùng thời gian | RC + ràng buộc `EXCLUDE USING gist (room WITH =, during WITH &&)` | Để DB giữ bất biến — mạnh nhất, không retry logic phức tạp |
| Báo cáo cuối ngày nhiều câu lệnh | `REPEATABLE READ READ ONLY` (hoặc `SERIALIZABLE READ ONLY DEFERRABLE`) | Snapshot nhất quán, không chặn ai |
| Hạn mức chi tiêu theo tháng | SERIALIZABLE (tranh chấp thấp: mỗi khách hàng một hạn mức) hoặc khóa dòng "hạn mức" | Bất biến tổng nhiều dòng |
| Hệ thống legacy JBoss + JPA, nhiều màn hình sửa | RC + optimistic `@Version` | Xung đột hiếm, phát hiện ở commit, báo người dùng ([pessimistic-vs-optimistic-lock.md](pessimistic-vs-optimistic-lock.md)) |

---

## 6. Common Mistakes

1. **Nâng isolation thay vì sửa câu ghi.** `REPEATABLE READ` cho bài toán tồn kho → retry storm ở sản phẩm hot (bảng trên: 3.340 vs 11.667 tx/s). Atomic UPDATE vừa đúng vừa nhanh hơn.
2. **Dùng SERIALIZABLE mà không retry.** Người dùng nhận lỗi 500 với "could not serialize access" — đúng về dữ liệu, sai về trải nghiệm. Mọi transaction SERIALIZABLE phải đi qua retry wrapper có backoff + giới hạn số lần + kiểm tra deadline ([DB-15](../database/15-timeout-chain/README.md)).
3. **Retry cả những thứ không idempotent** — gọi HTTP/gửi email bên trong transaction rồi retry → gửi 2 lần. Hiệu ứng phụ phải nằm ngoài transaction (outbox).
4. **Tin RR chặn write skew** (vì trong PG nó "mạnh hơn chuẩn"). Không — DB-11: onDutyLeft = 0 ở RR.
5. **SERIALIZABLE trên bảng thiếu index.** Seq Scan lấy SIRead lock cấp relation → hai transaction trên các dòng *không liên quan* vẫn xung đột (DB-11: false positive "2 DIFFERENT shifts → 40001"; thêm index → cả hai commit).
6. **Trộn mức isolation.** SSI chỉ đảm bảo cho các transaction **cùng chạy SERIALIZABLE**; một đường ghi ở RC có thể phá bất biến mà SSI không thấy.
7. **Áp kinh nghiệm từ DB khác.** MySQL InnoDB `REPEATABLE READ` (mặc định) dùng next-key lock cho locking read, còn `SELECT` thường đọc snapshot — hành vi khác hẳn PG; Oracle "SERIALIZABLE" thực chất là Snapshot Isolation (hở write skew); SQL Server mặc định RC dùng khóa (trừ khi bật `READ_COMMITTED_SNAPSHOT`).
8. **Benchmark trên dữ liệu nguội rồi kết luận "SERIALIZABLE không tốn gì".** Đúng với 10.000 tài khoản, sai hoàn toàn với 10.

---

## 7. Final Decision Rule (IMPORTANT)

👉 Bất biến nằm trên **1 dòng** → **READ COMMITTED + atomic `UPDATE ... WHERE <điều kiện>`** (hoặc `CHECK` constraint).
👉 Bất biến trên **tập dòng biết trước** → **READ COMMITTED + `SELECT ... ORDER BY id FOR UPDATE`**.
👉 Bất biến diễn đạt được bằng **ràng buộc DB** (`UNIQUE`, `EXCLUDE`, FK) → **dùng ràng buộc**, mức isolation nào cũng được.
👉 Bất biến **nhiều dòng / phụ thuộc vào sự vắng mặt**, tranh chấp **thấp–vừa** → **SERIALIZABLE + retry 40001** (có index, transaction ngắn).
👉 Cùng loại bất biến nhưng dữ liệu **nóng** → **materialize conflict**: tạo/khóa một dòng đại diện (`FOR UPDATE` dòng cha, advisory lock theo key) ở READ COMMITTED.
👉 Chỉ **đọc nhất quán** nhiều câu lệnh → **REPEATABLE READ READ ONLY**.
👉 Không chắc và chưa đo → mặc định **READ COMMITTED**, review mọi đường ghi theo 4 câu hỏi: ghi tương đối hay tuyệt đối? khóa gì? thứ tự khóa? ai retry?

---

## 8. Lesson Learned

- Mức isolation là **công cụ**, bất biến nghiệp vụ là **mục tiêu**. Viết bất biến ra giấy trước khi chọn.
- Ở PostgreSQL, "nâng isolation" không miễn phí: chi phí nằm ở **retry**, và tăng phi tuyến theo mức độ tranh chấp (×1 khi nguội, ×12,8 khi nóng trong benchmark).
- Code sai phổ biến nhất không phải chọn sai mức, mà là **đọc → tính ở app → ghi** ở READ COMMITTED — lỗi im lặng, chỉ thấy khi đối soát.
- Bài liên quan: [DB-10](../database/10-isolation-levels-anomalies/README.md) (anomaly), [DB-11](../database/11-write-skew-serializable/README.md) (write skew, SSI), [DB-12](../database/12-row-locks-skip-locked/README.md) (row lock), [DB-13](../database/13-advisory-locks-contention/README.md) (advisory lock), [pessimistic-vs-optimistic-lock.md](pessimistic-vs-optimistic-lock.md).

**Tài liệu:** PostgreSQL Docs — 13.2 Transaction Isolation; Ports & Grittner, *Serializable Snapshot Isolation in PostgreSQL* (VLDB 2012); Kleppmann, *DDIA* ch. 7; Berenson et al., *A Critique of ANSI SQL Isolation Levels* (1995).
