---
id: DB-17
title: "Partition bảng lớn và lưu trữ dữ liệu cũ"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-05, DB-09]
related_lessons: [DB-02, DB-05, DB-07, DB-09, DIST-05, DIST-11, CICD-10, SEC-08]
related_existing: []
last_updated: 2026-12-29
---

# DB-17 · Partition bảng lớn và lưu trữ dữ liệu cũ

> **TL;DR** — Partition là chia một bảng logic thành nhiều bảng thật, trong **cùng một** database.
> - Lý do tốt nhất để partition là **xóa dữ liệu cũ rẻ**: gỡ cả bảng con thay vì `DELETE` hàng triệu dòng.
> - Lý do thứ hai: truy vấn **có điều kiện trên khóa partition** chỉ đọc vài bảng con. Truy vấn không có điều kiện đó đọc *tất cả*, và chậm hơn trước.
> - Giá phải trả: khóa chính và mọi unique phải chứa khóa partition. Luật "một đơn một dòng" không còn được DB giữ hộ.
> - Thiếu partition của tháng tới thì `INSERT` lỗi. Phải có job tạo trước và cảnh báo.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals & Tuning |
| **Tiên quyết** | [DB-05](../05-composite-covering-index/README.md), [DB-09](../09-vacuum-bloat/README.md) |

**Phạm vi bắt buộc**
- khóa partition, range/list/hash
- partition pruning và khi nào nó không xảy ra
- giới hạn của unique, khóa ngoại
- tạo trước, gỡ, lưu trữ, xóa
- chuyển một bảng đang chạy sang partition

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Khi nào partition làm truy vấn *chậm hơn*? → §3.3
- Vì sao `DELETE` 20% bảng mà ổ đĩa không nhỏ lại? → §3.2
- Làm sao giữ được luật "duy nhất" khi bảng đã chia theo thời gian? → §3.4
- Chuyển bảng 500 triệu dòng đang chạy sang partition thế nào? → §3.6

**Ý tưởng lab / demo**
- Đếm số partition bị đọc với ba kiểu điều kiện; so `DELETE` với gỡ partition; bẫy partition mặc định

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1–E3 | nhìn một truy vấn nói được nó đọc mấy partition |
| 2 (75') | §3.4–§4 | E4, E5; chạy [lab/](./lab/README.md) | giải thích được vì sao unique phải chứa khóa partition |
| 3 (90') | §5–§8 | E6–E8 | viết được kế hoạch chuyển một bảng thật |

**Hướng tiếp cận:** đừng bắt đầu bằng "bảng to thì partition". Bắt đầu bằng hai câu: *dữ liệu này hết giá trị khi nào?* và *câu truy vấn hay chạy nhất lọc theo cột nào?* Hai câu cùng chỉ về một cột thì partition theo cột đó. Hai câu chỉ về hai cột khác nhau thì phải chọn, và bài này giúp bạn chọn.

## 1. Vấn đề: tại sao phải biết cái này?

Bảng `payment_event` nhận 5 triệu dòng mỗi ngày. Sau một năm: 1,8 tỉ dòng. Nghiệp vụ chỉ xem 90 ngày gần nhất. Mỗi đêm, một job chạy `DELETE … WHERE created_at < now() - interval '90 days'`.

- Job đêm đầu chạy 40 phút, sau đó càng lâu.
- WAL tăng vọt, replica trễ.
- Autovacuum chạy cả ngày trên bảng đó và vẫn không kịp.
- Ổ đĩa **không nhỏ lại** dù đã xóa.

Thêm index không giúp: mỗi index còn làm `DELETE` nặng hơn. Vấn đề là *đơn vị xóa*: DB xóa từng dòng trong khi nghiệp vụ muốn bỏ cả một ngày.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** hồ sơ giấy. Bỏ tất cả vào một thùng lớn thì muốn hủy hồ sơ năm 2020 phải lật từng tờ. Chia mỗi tháng một thùng thì chỉ việc khiêng thùng đi.

```mermaid
flowchart TB
    Q["SELECT … WHERE created_at trong tháng 3"] --> P["payment_event (bảng cha, không chứa dòng nào)"]
    P -. "bỏ qua" .-> A["2027_01"]
    P -. "bỏ qua" .-> B["2027_02"]
    P ==> C["2027_03"]
    P -. "bỏ qua" .-> D["2027_04"]
    A --> X["DETACH → xuất ra kho → DROP"]
```

**Chỗ ẩn dụ không còn đúng:** tìm một hồ sơ theo *tên người* thì chia thùng theo tháng khiến bạn phải mở mọi thùng. Trong một thùng lớn có mục lục theo tên, việc đó lại nhanh hơn. Đây chính là mặt trái của partition.

## 3. Cơ chế bên trong

### 3.1 Bảng cha rỗng, bảng con là bảng thật

```sql
CREATE TABLE payment_event (
  id bigint GENERATED ALWAYS AS IDENTITY,   -- identity trên bảng partition: từ PostgreSQL 17
  order_id bigint NOT NULL, payload text NOT NULL, created_at timestamptz NOT NULL,
  PRIMARY KEY (id, created_at)
) PARTITION BY RANGE (created_at);

CREATE TABLE payment_event_2027_03 PARTITION OF payment_event
  FOR VALUES FROM ('2027-03-01+07') TO ('2027-04-01+07');   -- lấy cận dưới, bỏ cận trên
```

Mỗi bảng con có file, index, thống kê và lịch vacuum riêng. Bảng cha chỉ là *định nghĩa và luật chia*. Ba kiểu chia:

| Kiểu | Chia theo | Hợp với | Không hợp với |
| :--- | :--- | :--- | :--- |
| `RANGE` | khoảng giá trị | log, sự kiện, giao dịch theo thời gian | dữ liệu không già đi |
| `LIST` | giá trị cụ thể | vùng, vài khách lớn | hàng nghìn giá trị |
| `HASH` | băm của khóa | dàn đều, giảm tranh chấp trên một bảng quá nóng | dọn dữ liệu cũ: không giúp gì |

Ghi rõ múi giờ trong cận. `'2027-03-01'` trống trơn được hiểu theo múi giờ của *phiên chạy lệnh*: tạo partition từ máy UTC và từ máy Việt Nam ra hai ranh giới lệch nhau 7 giờ.

### 3.2 Vì sao `DELETE` không trả lại ổ đĩa?

`DELETE` chỉ đánh dấu dòng là chết ([DB-08](../08-mvcc/README.md)). `VACUUM` biến chỗ đó thành *chỗ trống để ghi tiếp trong cùng file*, không trả cho hệ điều hành, trừ phần trống nằm ở cuối file. Còn `DROP TABLE` xóa hẳn file.

Đo trong lab, bỏ 1 trong 6 tháng (mỗi tháng 20.000 dòng):

| Cách | Thời gian | Ổ đĩa trước → sau |
| :--- | ---: | :--- |
| `DELETE` rồi `VACUUM` | 7 ms (chưa tính VACUUM) | 21.216 → 21.248 kB: **không giảm** |
| `DETACH CONCURRENTLY` rồi `DROP` | 52 ms | bảng con biến mất hẳn |

Chú ý: với bảng nhỏ, `DELETE` còn **nhanh hơn**. Lợi ích của partition không nằm ở vài mili giây đó. Nó nằm ở chỗ chi phí `DELETE` tăng theo *số dòng* (cộng WAL, cộng index, cộng vacuum), còn chi phí gỡ bảng con gần như không phụ thuộc số dòng. Bảng nhỏ thì đừng partition.

### 3.3 Pruning: khi nào chỉ đọc một bảng con?

Planner so điều kiện `WHERE` với cận của từng partition và loại những bảng chắc chắn không có kết quả. Đo trong lab với 6 partition:

| Điều kiện | Số partition bị đọc | Vì sao |
| :--- | :---: | :--- |
| `created_at >= '2027-03-01+07' AND created_at < '2027-04-01+07'` | **1** | so được trực tiếp với cận |
| `order_id = 42` | **6** | không nói gì về thời gian |
| `date_trunc('month', created_at) = '2027-03-01+07'` | **6** | planner không suy ngược được qua hàm |

Dòng giữa trả lời câu "khi nào partition làm chậm hơn". Trước đây tìm theo `order_id` là *một* lần dò B-tree. Giờ là 6 lần, và sau ba năm chia theo tháng là 36 lần. Mỗi lần rẻ, nhưng cộng lại cả I/O lẫn thời gian lập kế hoạch.

Có ba lúc loại partition: lúc lập kế hoạch (giá trị hằng), lúc bắt đầu chạy (tham số của prepared statement), và trong lúc chạy (giá trị từ vòng lặp ngoài của nested loop). Hai loại sau hiện `Subplans Removed: N` hoặc `(never executed)` trong `EXPLAIN ANALYZE`.

**Cách sống với truy vấn theo `order_id`:** thêm điều kiện thời gian mà nghiệp vụ biết sẵn (`created_at >= ngày tạo đơn`). Nếu không có, dùng khóa mang thời gian như UUIDv7, hoặc chấp nhận đọc mọi partition đang nóng.

### 3.4 Vì sao unique phải chứa khóa partition?

Mỗi bảng con có index riêng; PostgreSQL **không có index chung** cho cả bảng cha. Muốn bảo đảm `order_id` là duy nhất trên toàn bảng thì mỗi lần ghi phải khóa và dò mọi bảng con. PostgreSQL không làm việc đó mà từ chối thẳng:

```text
ERROR: unique constraint on partitioned table must include all partitioning columns
```

"Sửa" bằng `UNIQUE (order_id, created_at)` thì lệnh chạy được, nhưng luật đã đổi nghĩa: lab chèn cùng một `order_id` vào tháng 1 và tháng 2, cả hai đều vào. **Đây là bẫy nguy hiểm nhất của bài**, vì mọi thứ trông vẫn đúng cho tới khi có giao dịch trùng nằm ở hai bên nửa đêm cuối tháng.

Ba cách giữ luật thật:

1. **Bảng khóa riêng, không partition:** `payment_key(order_id PRIMARY KEY, created_at)`, ghi cùng transaction. Bảng này hẹp, dọn riêng được.
2. **Khóa sinh từ thời gian:** cùng một giao dịch luôn cho cùng `created_at` (lấy từ sự kiện gốc, *không* dùng `now()`), nên bản trùng rơi vào cùng partition.
3. **Partition theo chính khóa đó** (`HASH (order_id)`): giữ được luật nhưng mất khả năng dọn theo thời gian.

Khóa ngoại trỏ tới bảng partition cũng phải mang đủ khóa chính `(id, created_at)`. Vì vậy bảng *được nhiều bảng khác trỏ tới*, như `orders`, thường không phải ứng viên tốt. Bảng log, sự kiện, outbox thì rất tốt.

### 3.5 Vòng đời: tạo trước, gỡ, lưu, xóa

**Tạo trước.** Không có partition phù hợp thì `INSERT` lỗi: `no partition of relation "payment_event" found for row`. Job chạy hằng ngày, tạo sẵn ít nhất 3 tháng tới, và cảnh báo khi còn dưới 2.

**Partition mặc định có nên có không?** Nó hứng mọi dòng lạc, nghe an toàn. Nhưng lab cho thấy hai hậu quả:
- Một dòng tháng 7 lọt vào đó thì **không tạo được** partition tháng 7 nữa: `updated partition constraint for default partition would be violated by some row`.
- Khi có partition mặc định, `DETACH … CONCURRENTLY` bị từ chối.

Nên: không dùng partition mặc định cho chia theo thời gian; để `INSERT` lỗi rõ ràng và có cảnh báo sớm. Nếu vẫn dùng, phải cảnh báo ngay khi nó có dòng đầu tiên.

**Gỡ và lưu.** Trình tự an toàn:

```mermaid
flowchart LR
    D["DETACH CONCURRENTLY"] --> E["Xuất ra kho<br/>(Parquet, CSV nén)"] --> V["Kiểm: số dòng,<br/>tổng tiền, checksum"] --> R["Thử đọc lại<br/>từ kho"] --> X["DROP TABLE"]
```

`DETACH` thường lấy khóa `ACCESS EXCLUSIVE` trên bảng cha: ngắn, nhưng có thể gây hàng đợi khóa ([CICD-10](../../../02-devops-and-cloud/ci-cd-pipelines/10-db-migration-expand-contract/README.md)). Bản `CONCURRENTLY` (từ PostgreSQL 14) không chặn đọc ghi, nhưng không chạy được trong transaction.

Đừng `DROP` khi chưa *đọc lại được* từ kho. Một file nén hỏng chỉ lộ ra vào ngày kiểm toán hỏi tới.

### 3.6 Chuyển bảng 500 triệu dòng đang chạy

Không có lệnh `ALTER TABLE … PARTITION BY`. Cách ít rủi ro nhất với dữ liệu theo thời gian là **biến bảng cũ thành một partition**:

1. Trên bảng cũ: `ADD CONSTRAINT old_range CHECK (created_at < '2027-04-01+07') NOT VALID`, rồi `VALIDATE CONSTRAINT`. Validate quét bảng nhưng không chặn đọc ghi. Chọn mốc trong tương lai gần để bảng cũ vẫn nhận dữ liệu tới lúc đó.
2. Chuẩn bị khóa: tạo sẵn unique index `(id, created_at)` bằng `CREATE UNIQUE INDEX CONCURRENTLY`.
3. Trong một transaction ngắn, có `lock_timeout`: đổi tên bảng cũ, thay khóa chính, tạo bảng cha mang tên cũ, `ATTACH` bảng cũ, `ATTACH` các tháng mới. Nhờ `CHECK` đã hợp lệ, `ATTACH` **không phải quét** 500 triệu dòng.
4. Từ tháng 4, dữ liệu mới vào partition mới. Bảng cũ khi quá hạn thì gỡ nguyên khối.

Thứ hay quên: sequence/identity phải tiếp tục từ giá trị cũ, quyền (`GRANT`), khóa ngoại trỏ tới bảng cũ, và publication của CDC (`publish_via_partition_root`).

> ⚠️ Trình tự lệnh này đã chạy thử trên bảng 1.000 dòng (PostgreSQL 17.5, 29/12/2026). Thời gian khóa trên bảng lớn và lúc có tải thì **chưa đo**; hãy diễn tập trên bản sao trước.

### 3.7 Bao nhiêu partition là vừa?

Mỗi partition thêm việc cho planner và thêm khóa: truy vấn không loại được gì trên bảng có 1.000 partition, mỗi cái 4 index, phải đụng 5.000 đối tượng. Ước lượng: chọn cỡ sao cho partition đang nóng (kèm index) nằm vừa trong RAM, và tổng số ở mức vài chục tới vài trăm.

Ví dụ §1: 5 triệu dòng/ngày × 300 byte ≈ 1,5 GB/ngày, 45 GB/tháng. Giữ 90 ngày: chia theo ngày là khoảng 95 partition 1,5 GB; chia theo tháng là 4 partition 45 GB. Chia theo **ngày** hợp hơn: vừa RAM và dọn mịn.

## 4. Code minh họa

### 4.1 Sai
```sql
-- Bọc cột trong hàm: đọc mọi partition
SELECT sum(amount) FROM payment_event WHERE created_at::date = '2027-03-08';
-- Tưởng là chống trùng
CREATE UNIQUE INDEX ON payment_event (order_id, created_at);
```

### 4.2 Đúng
```sql
SELECT sum(amount) FROM payment_event
WHERE created_at >= '2027-03-08+07' AND created_at < '2027-03-09+07';

INSERT INTO payment_key (order_id) VALUES (42) ON CONFLICT DO NOTHING;   -- 0 dòng = trùng, dừng
```

Job bảo trì lũy đẳng: [PartitionMaintainer.java](./lab/src/main/java/lab/database/partitioning/PartitionMaintainer.java). Trong production cân nhắc extension **pg_partman**, đã xử lý sẵn phần lớn trường hợp biên.

### 4.3 Legacy corner
Oracle có partition từ lâu, thêm hai thứ PostgreSQL không có: **global index** (unique không cần chứa khóa partition, đổi lại khi `DROP PARTITION` phải bảo trì index đó) và **interval partitioning** (tự tạo partition mới). Mang thiết kế từ Oracle sang PostgreSQL thì hai chỗ này sẽ gãy đầu tiên. JDBC thuần không cần đổi gì: bảng cha dùng như bảng thường. Chỉ cần kiểm lại số dòng trả về của `INSERT` nếu dùng partition kiểu trigger đời cũ.

## 5. Quan sát & đo đạc

```sql
-- Kích thước từng partition
SELECT inhrelid::regclass AS name, pg_size_pretty(pg_total_relation_size(inhrelid))
FROM pg_inherits WHERE inhparent = 'payment_event'::regclass ORDER BY 1;
```
- **Số ngày còn lại được phủ bởi partition tương lai.** Đây là cảnh báo quan trọng nhất.
- Số partition bị đọc của 10 truy vấn hay chạy nhất (`EXPLAIN`).
- Autovacuum **không** tự `ANALYZE` bảng cha, chỉ các bảng con. Truy vấn trải nhiều partition có thể ước lượng sai: chạy `ANALYZE payment_event` định kỳ.

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Không partition, index tốt | đơn giản, unique thật | xóa hàng loạt đắt | dưới cỡ 100 triệu dòng, hoặc không xóa |
| `DELETE` theo lô nhỏ | không đổi schema | WAL, bloat | xóa ít, đều đặn |
| Range theo thời gian | dọn rẻ, truy vấn gần đây nhanh | unique, truy vấn theo khóa khác | log, sự kiện, outbox |
| Chuyển sang kho khác | DB chính nhỏ | hai nơi để truy vấn | dữ liệu chỉ để tra cứu hiếm |

Nếu không xóa dữ liệu theo thời gian *và* truy vấn chính không lọc theo khóa partition, partition chỉ thêm phức tạp. Bảng 50 triệu dòng với index đúng vẫn trả lời trong vài mili giây.

Partition khác **sharding** ([DIST-05](../../distributed-systems/05-partitioning-consistent-hashing/README.md)): partition vẫn nằm trên một máy, không tăng năng lực ghi của máy đó.

## 7. Cạm bẫy production

1. **Nửa đêm ngày 1, mọi `INSERT` lỗi** → job tạo partition hỏng từ hai tháng trước mà không ai biết → tạo trước 3 kỳ, cảnh báo theo số kỳ còn lại, không theo "job có chạy".
2. **Giao dịch trùng ở ranh giới tháng** → unique `(order_id, created_at)` không chặn → bảng khóa riêng.
3. **Truy vấn chậm dần theo tháng dù dữ liệu nóng không tăng** → thiếu điều kiện thời gian, đọc mọi partition → thêm điều kiện, kiểm bằng `EXPLAIN` trong review.
4. **Ranh giới lệch 7 giờ** → cận không ghi múi giờ, job chạy trên máy UTC → luôn ghi `+07` hoặc dùng UTC cho mọi cận.
5. **Partition mặc định có dữ liệu** → không tạo được tháng mới → chuyển dòng ra trước; tốt hơn là đừng dùng nó.

## 8. Liên hệ thực tế công việc

Tìm ba bảng lớn nhất ở hệ bạn đang làm. Với mỗi bảng, hỏi: *dòng cũ nhất có ai cần không, ai quyết định điều đó?* Câu trả lời thường là "chưa ai quyết". Có được **thời hạn lưu** bằng văn bản quan trọng hơn mọi kỹ thuật ở trên; nó cũng là yêu cầu bảo vệ dữ liệu cá nhân ([SEC-08](../../security/08-audit-log-data-protection/README.md)).

Trong [Project 1](../../../04-projects/01-distributed-backend-system/MILESTONES.md), ứng viên đầu tiên là bảng `outbox`: ghi nhiều, đọc một lần, bỏ sau vài ngày.

## 9. Self-check — Explain-back

1. Vì sao gỡ partition rẻ hơn `DELETE`, và vì sao `DELETE` không làm ổ đĩa nhỏ lại?
2. Cho ví dụ một truy vấn chậm đi sau khi partition. Vì sao?
3. Vì sao PostgreSQL bắt unique phải chứa khóa partition? Làm sao vẫn giữ được luật duy nhất?
4. Partition mặc định gây ra hai vấn đề nào?
5. Partition và sharding khác nhau ở điểm nào?

## 10. Cheatsheet 1 trang

- Chọn khóa partition = cột quyết định *khi nào dữ liệu hết hạn*.
- Điều kiện để trần trên khóa: `>= … AND < …`, không bọc hàm.
- Unique phải chứa khóa partition → luật thật cần bảng khóa riêng.
- Tạo trước ≥ 3 kỳ, cảnh báo khi còn < 2.
- `DETACH CONCURRENTLY` → xuất → kiểm → đọc lại thử → `DROP`.
- Vài chục tới vài trăm partition. Nhớ `ANALYZE` bảng cha.

## 11. Tài liệu tham khảo

- PostgreSQL docs: [Table Partitioning](https://www.postgresql.org/docs/17/ddl-partitioning.html) (gồm mục Limitations và Best Practices), [ALTER TABLE … DETACH PARTITION](https://www.postgresql.org/docs/17/sql-altertable.html), [Routine Vacuuming](https://www.postgresql.org/docs/17/routine-vacuuming.html).
- [pg_partman](https://github.com/pgpartman/pg_partman).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
