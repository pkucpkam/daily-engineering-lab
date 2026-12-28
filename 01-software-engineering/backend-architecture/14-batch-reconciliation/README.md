---
id: ARCH-14
title: "Xử lý theo lô và đối soát: chunk, chạy lại an toàn, Spring Batch"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-03]
related_lessons: [ARCH-03, ARCH-05, ARCH-12, DB-09, DB-12, DIST-10, INC-20]
related_existing: []
last_updated: 2026-12-28
---

# ARCH-14 · Xử lý theo lô và đối soát: chunk, chạy lại an toàn, Spring Batch

> **TL;DR** — Job theo lô sẽ chết giữa chừng. Thiết kế nó để **chạy lại là chuyện bình thường**.
> - Chia thành **chunk**, mỗi chunk một transaction. Chết thì chỉ mất chunk đang làm.
> - **Checkpoint nằm cùng transaction với dữ liệu.** Để ngoài thì chạy lại sẽ làm trùng: lab đo 110 khoản phí cho 100 hợp đồng.
> - Đừng lật trang bằng `OFFSET` trên tập đang bị chính job làm nhỏ đi: **bỏ sót đúng một nửa**, không một lỗi nào.
> - `COMPLETED` nghĩa là "chạy xong", không phải "đúng". Chỉ **đối soát với nguồn** mới biết đúng.
> - Lớp chặn cuối cùng là `UNIQUE (contract_id, business_date)`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |
| **Tiên quyết** | [ARCH-03](../03-transactional-pitfalls/README.md) |

**Phạm vi bắt buộc**
- chunk, checkpoint, restart
- lũy đẳng theo ngày nghiệp vụ
- đọc dữ liệu lớn: cursor, keyset, bẫy OFFSET
- Spring Batch: JobInstance, JobExecution, skip, retry
- chạy song song, tránh chạy chồng
- đối soát

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Checkpoint đặt ở đâu để không mất, không trùng? → §3.2
- Vì sao job báo thành công mà vẫn thiếu dữ liệu? → §3.4, §3.7
- Spring Batch chống chạy trùng bằng gì, và người ta vô tình tắt nó thế nào? → §3.5

**Ý tưởng lab / demo**
- Giết job giữa chừng rồi chạy lại; so OFFSET với keyset; đối soát tìm dòng bị bỏ qua

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1, E2 | chỉ ra được điều gì xảy ra nếu job chết ở *từng* dòng code |
| 2 (75') | §3.4–§3.7 | E3, E4; chạy [lab/](./lab/README.md) | viết được câu SQL đối soát cho một job bất kỳ |
| 3 (cuối tuần) | §4–§8 | E5–E8, rồi [INC-20](../../../03-production-troubleshooting/incident-labs/20-batch-skips-half/README.md) | trả lời được "chạy lại job này có an toàn không?" cho job ở công ty |

**Hướng tiếp cận:** đọc job viết tay (`HandmadeFeeJob`) trước, Spring Batch sau. Framework chỉ làm hộ đúng những việc bạn vừa thấy ở bản viết tay.

## 1. Vấn đề: tại sao phải biết cái này?

Job tính lãi đêm chạy 2 giờ cho 3 triệu hợp đồng. 03:40, DB khởi động lại, job chết. Người trực đứng trước một câu hỏi: **chạy lại có an toàn không?** Không ai biết. Chạy lại thì có thể tính lãi hai lần. Không chạy thì thiếu. 07:00 chi nhánh mở cửa.

API lỗi thì người dùng bấm lại. Job lỗi thì không ai thấy, và một lần lỗi nhân lên hàng triệu dòng. Trong hệ thống doanh nghiệp (ngân hàng, bảo hiểm, viễn thông), phần lớn tiền chảy qua các job như thế này chứ không qua API.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** chép tay một cuốn sách dày. Bạn chép từng trang, xong trang nào kẹp thẻ đánh dấu ở trang đó. Mệt thì nghỉ, hôm sau mở đúng chỗ có thẻ.

```mermaid
flowchart LR
    C["Đọc checkpoint"] --> R["Đọc 1 chunk: id > last ORDER BY id"]
    R -->|còn| T["MỘT transaction:<br/>ghi kết quả + ghi checkpoint"]
    T --> R
    R -->|hết| D["Đối soát với nguồn"]
    D -->|lệch| A["Cảnh báo, KHÔNG báo thành công"]
    D -->|khớp| OK["Xong"]
```

**Chỗ ẩn dụ không còn đúng:** chép xong một trang và kẹp thẻ là hai động tác. Bị gọi đi ở giữa thì hôm sau chép trùng một trang. Trong DB, bạn gộp được hai động tác thành một bằng transaction. Khi kết quả nằm *ngoài* DB (gửi email, gọi API) thì không gộp được nữa, và phải dựa vào lũy đẳng.

## 3. Cơ chế bên trong

### 3.1 Chunk: chọn cỡ nào?

| | Một transaction cho tất cả | Mỗi dòng một transaction | Chunk 100–1.000 |
| :--- | :--- | :--- | :--- |
| Chết giữa chừng | mất hết (lab: 0/100) | mất 1 dòng | mất 1 chunk (lab: giữ 90/100) |
| Chi phí commit | 1 lần `fsync` | N lần | N/chunk lần |
| Khóa | giữ tới cuối job, chặn API | rất ngắn | ngắn |
| Ảnh hưởng khác | transaction dài cản VACUUM ([DB-09](../../database/09-vacuum-bloat/README.md)), replica trễ | — | — |

Bắt đầu với 500 rồi đo. Tăng cỡ chunk có lợi tới khi `fsync` không còn là phần chính; quá đó chỉ làm khóa lâu hơn và mất nhiều hơn khi chết. Với JPA, nhớ `flush()` và `clear()` mỗi chunk, nếu không persistence context phình ra ([ARCH-12](../12-jpa-hibernate-internals/README.md)).

### 3.2 Checkpoint: trong hay ngoài transaction?

Có đúng ba cách đặt, và chỉ một cách đúng:

| Thứ tự | Chết ở giữa thì | Kết quả |
| :--- | :--- | :--- |
| Checkpoint trước, dữ liệu sau | đã đánh dấu nhưng chưa làm | **mất** một chunk |
| Dữ liệu trước, checkpoint sau | đã làm nhưng chưa đánh dấu | **trùng** một chunk (lab: 110 khoản phí cho 100 hợp đồng) |
| Cùng một transaction | cả hai, hoặc không cái nào | đúng |

Đây chính là câu hỏi offset của Kafka ([DIST-10](../../distributed-systems/10-delivery-semantics/README.md)) trong bộ quần áo khác.

### 3.3 Lũy đẳng: lớp chặn thứ hai

Checkpoint chống *job tự chạy lại*. Nó không chống được người vận hành xóa checkpoint, hai máy cùng chạy, hay cron bấm hai lần. Vì vậy kết quả phải mang **khóa nghiệp vụ**:

```sql
ALTER TABLE fee ADD CONSTRAINT uq_fee UNIQUE (contract_id, business_date);
INSERT INTO fee (contract_id, business_date, amount) VALUES (?, ?, ?)
ON CONFLICT (contract_id, business_date) DO NOTHING;
```

Hai lưu ý hay quên:

- **`business_date` là tham số, không phải `now()`.** Job của ngày 31 chạy lại lúc 00:10 ngày 1 vẫn phải ghi ngày 31. Trong code job, thấy `LocalDate.now()` là thấy một lỗi đang chờ.
- **Ghi theo kiểu đặt giá trị, không cộng dồn.** `SET balance = balance + lãi` không lũy đẳng. Ghi một dòng bút toán có khóa duy nhất rồi tính số dư từ đó thì có.

Lab **cố ý bỏ** constraint này để bạn thấy điều gì xảy ra khi chỉ có một lớp. Thêm nó là bài E6.

### 3.4 Đọc dữ liệu lớn, và cái bẫy OFFSET

| Cách | Hoạt động | Coi chừng |
| :--- | :--- | :--- |
| Nạp hết vào `List` | đơn giản | OOM khi dữ liệu lớn |
| Cursor (`fetchSize`) | một truy vấn, kéo dần | giữ connection và snapshot suốt job; với PostgreSQL phải tắt auto-commit thì `fetchSize` mới có tác dụng |
| `OFFSET` | trang n = bỏ qua n × cỡ trang | chậm dần, **và sai khi tập co lại** |
| **Keyset** `id > ?` | nhớ khóa cuối | cần cột sắp xếp duy nhất và có index |

Bẫy: job đọc `WHERE status = 'PENDING'`, làm xong đổi thành `DONE`.

```text
Tập PENDING:   [1..10][11..20][21..30][31..40]…
Trang 0, OFFSET 0  → làm 1..10, chúng rời khỏi tập
Tập PENDING:   [11..20][21..30][31..40]…
Trang 1, OFFSET 10 → bỏ qua 11..20, làm 21..30      ← 11..20 bị sót
```

Mỗi trang làm được thì bỏ sót một trang: **50/100** trong lab. Không exception, không log lỗi, job báo xong. `JpaPagingItemReader` và `RepositoryItemReader` của Spring Batch lật trang bằng offset nên dính bẫy này; `JdbcPagingItemReader` dùng khóa sắp xếp nên không.

### 3.5 Spring Batch: bốn khái niệm

| Khái niệm | Nghĩa |
| :--- | :--- |
| `Job` | định nghĩa: gồm các `Step` |
| `JobInstance` | *một lần cần làm*: job + tham số định danh, ví dụ `feeJob, businessDate=2027-01-31` |
| `JobExecution` | *một lần thử* của instance đó. Chết rồi chạy lại là execution thứ hai của **cùng** instance |
| `ExecutionContext` | checkpoint, lưu trong bảng `BATCH_*`, commit cùng transaction với chunk |

Hệ quả rất hay: chạy lại với cùng tham số thì (a) lần trước thất bại: tiếp tục từ chunk dở (lab: chết ở 57, chạy lại chỉ đọc 50 dòng còn lại); (b) lần trước thành công: bị từ chối với `JobInstanceAlreadyCompleteException`.

**Cách người ta vô tình tắt bảo vệ này:** gặp exception đó khi test, tìm trên mạng, thêm `.addLong("time", System.currentTimeMillis())`. Từ đó mỗi lần chạy là một instance mới, không restart, không chống trùng. Lab: **200** khoản phí. Muốn có tham số phụ, thêm nó dưới dạng không định danh: `addLong("requestedAt", value, false)`.

Điều kiện để "cùng transaction" ở trên là thật: bảng `BATCH_*` và bảng nghiệp vụ phải dùng **chung một transaction manager**. Tách hai DB là quay lại trường hợp "checkpoint ở ngoài".

### 3.6 Skip, retry và khi nào phải chết

Không phải lỗi nào cũng giống nhau:

| Lỗi | Ví dụ | Xử lý |
| :--- | :--- | :--- |
| Tạm thời | deadlock, mất kết nối thoáng qua | **retry** có giới hạn, có backoff |
| Của riêng một dòng | số dư âm, sai định dạng | **skip**, ghi vào bảng lỗi, có người xử lý |
| Của cả hệ thống | DB chết, thiếu cấu hình, sai file | **dừng ngay**. Skip ở đây là bỏ cả triệu dòng |

`skipLimit` là cầu chì: 5 dòng hỏng là dữ liệu bẩn, 50.000 dòng hỏng là sai file. Đặt nó theo số dòng hỏng bạn *thường thấy*, đừng đặt `Integer.MAX_VALUE` cho job khỏi đỏ.

Khi một chunk có dòng lỗi lúc **ghi**, Spring Batch rollback cả chunk rồi thử lại từng dòng để tìm thủ phạm. Processor vì thế có thể bị gọi nhiều lần cho cùng một dòng: đừng gửi email trong processor.

### 3.7 Đối soát: cách duy nhất để biết là đúng

Job báo `COMPLETED`, `skipCount = 3`. Ai đọc con số đó? Trong lab, `COMPLETED` đi kèm ba hợp đồng không được thu phí, và chỉ câu đối soát tìm ra tên chúng.

Đối soát phải **độc lập** với job: so *kết quả* với *nguồn*, không dùng bộ đếm của chính job.

| Mức | So gì | Bắt được |
| :--- | :--- | :--- |
| 1. Số dòng | bao nhiêu hợp đồng phải thu, bao nhiêu đã thu | sót |
| 2. Tổng tiền | tổng hai bên | sót, sai số tiền |
| 3. Từng khóa | anti-join hai chiều | sót, thừa, trùng, **và là dòng nào** |

Mức 1 và 2 có thể khớp do hai lỗi bù nhau (sót một, trùng một). Mức 3 mới kết luận được. Với bên ngoài (ngân hàng, cổng thanh toán), nhận file của họ và so từng mã giao dịch, có một danh sách "chênh lệch chờ xử lý" với người phụ trách và thời hạn.

### 3.8 Song song và chạy chồng

- **Chia theo khoảng khóa** (partition): `id % 8`, hoặc khoảng id. Mỗi phần có checkpoint riêng. Chia lệch thì phần lớn nhất quyết định tổng thời gian.
- **Hàng đợi trong DB:** nhiều worker cùng lấy việc bằng `FOR UPDATE SKIP LOCKED` ([DB-12](../../database/12-row-locks-skip-locked/README.md)).
- **Chạy chồng:** đêm nay chạy quá 24 giờ, đêm mai khởi động. `@Scheduled` trên 3 pod là 3 job. Cần khóa: ShedLock, advisory lock, hoặc `concurrencyPolicy: Forbid` của Kubernetes CronJob. Khóa là để *đỡ phí công*; khóa nghiệp vụ duy nhất ở §3.3 mới là thứ bảo đảm đúng.

## 4. Code minh họa

```java
// SAI: bốn lỗi trong tám dòng
@Scheduled(cron = "0 0 1 * * *")
@Transactional                                              // 1. một transaction cho cả triệu dòng
public void chargeFees() {
    for (Contract c : repository.findAll()) {               // 2. nạp hết vào bộ nhớ
        try { fees.save(new Fee(c.getId(), LocalDate.now(), 1000)); }  // 3. ngày lấy từ đồng hồ
        catch (Exception e) { log.error("lỗi", e); }        // 4. nuốt lỗi, job vẫn "xanh"
    }
}
```

Bản đúng viết tay: [HandmadeFeeJob](./lab/src/main/java/lab/architecture/batch/HandmadeFeeJob.java); bản Spring Batch: [SpringFeeJobConfig](./lab/src/main/java/lab/architecture/batch/SpringFeeJobConfig.java).

### 4.1 Legacy corner (Java 7 / JDBC, stored procedure)

- Không có Spring Batch vẫn làm được: bảng `job_checkpoint` và vòng lặp như bản viết tay. `setAutoCommit(false)`, `addBatch`/`executeBatch`, commit mỗi chunk.
- Oracle PL/SQL: `BULK COLLECT … LIMIT 1000` kèm `FORALL … SAVE EXCEPTIONS`, commit mỗi vòng. Coi chừng lỗi `ORA-01555` khi giữ cursor mở qua nhiều lần commit: đọc theo khóa thay vì cursor dài.
- Trước khi sửa job cũ, viết câu đối soát **trước**. Nó vừa là test, vừa cho biết job cũ đang sai bao nhiêu.

## 5. Quan sát & đo đạc

Mỗi lần chạy phát ra: `read`, `written`, `skipped`, thời gian, `business_date`. Cảnh báo khi:

- Job **không chạy** (không có tín hiệu nào sau 02:00). Đây là lỗi hay gặp nhất và cảnh báo kiểu "có lỗi thì báo" không bắt được. Dùng kiểu *dead man's switch*: báo khi thiếu tín hiệu thành công.
- `written / read` lệch so với trung bình 7 ngày.
- Đối soát khác 0.
- Thời gian chạy tăng dần: ngoại suy xem tháng nào chạm giờ mở cửa.

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Một câu SQL (`INSERT … SELECT`) | nhanh nhất, đơn giản nhất | một transaction dài, khó xử lý từng dòng lỗi | dưới vài trăm nghìn dòng, logic diễn đạt được bằng SQL |
| Job viết tay + checkpoint | ít phụ thuộc, dễ hiểu | tự lo thống kê, restart | 1–2 job đơn giản |
| Spring Batch | restart, skip, thống kê có sẵn | thêm bảng, thêm khái niệm | nhiều job, có file, có dữ liệu bẩn |
| Xử lý từng sự kiện (Kafka) | kết quả gần tức thời, không có "đêm" | phức tạp hơn; vẫn cần đối soát | nghiệp vụ cần ngay |

Nhiều "job đêm" tồn tại vì ngày xưa máy yếu. Hỏi nghiệp vụ xem có cần chờ tới đêm không.

## 7. Cạm bẫy production

1. **OFFSET trên tập co lại** — thiếu một nửa, không lỗi → trạng thái đổi ngay trong lúc lật trang → keyset, và đối soát.
2. **Timestamp trong tham số job** — bấm chạy hai lần là thu tiền hai lần → mỗi lần là một JobInstance mới → tham số định danh chỉ gồm khóa nghiệp vụ.
3. **`LocalDate.now()` trong job** — chạy lại sau nửa đêm thì ghi sai ngày → truyền `businessDate`.
4. **`catch (Exception)` rồi đi tiếp** — DB chết mà job vẫn "chạy xong" với 0 dòng → phân loại lỗi, có `skipLimit`.
5. **Gọi API ngoài trong transaction của chunk** — giữ connection 500 × 200 ms = 100 giây; rollback không thu hồi được lời gọi → ghi việc cần làm vào bảng, bước sau mới gọi, có idempotency key.
6. **Job và API dùng chung pool** — 01:00 API timeout → tách pool cho job ([DB-14](../../database/14-connection-pool-sizing/README.md)).

## 8. Liên hệ thực tế công việc

Chọn một job đang chạy ở công ty. Viết câu trả lời cho: *chết ở dòng 40% thì trạng thái dữ liệu thế nào? Chạy lại có an toàn không? Ai biết nếu nó không chạy?* Rồi viết một câu SQL đối soát và chạy cho 30 ngày gần nhất. Đừng ngạc nhiên nếu kết quả khác 0.

## 9. Self-check — Explain-back

1. Vì sao checkpoint phải nằm cùng transaction với dữ liệu? Hai cách đặt còn lại sai thế nào?
2. Giải thích bằng hình vì sao OFFSET bỏ sót đúng một nửa.
3. JobInstance khác JobExecution thế nào, và thêm timestamp vào tham số thì mất gì?
4. Khi nào skip, khi nào retry, khi nào phải dừng?
5. Job báo COMPLETED. Vì sao chưa đủ, và đối soát phải so cái gì với cái gì?

## 10. Cheatsheet 1 trang

- Chunk = transaction = đơn vị mất khi chết.
- Checkpoint cùng transaction. Khóa nghiệp vụ duy nhất là lớp thứ hai.
- `businessDate` là tham số. Không `now()`.
- Keyset, không OFFSET.
- Retry lỗi tạm, skip dòng hỏng (có hạn mức), dừng khi hệ hỏng.
- Không chạy cũng là lỗi: cảnh báo khi *thiếu* tín hiệu.
- `COMPLETED` ≠ đúng. Đối soát từng khóa, hai chiều, độc lập với job.

## 11. Tài liệu tham khảo

- [Spring Batch Reference](https://docs.spring.io/spring-batch/reference/): đọc *The Domain Language of Batch*, *Chunk-oriented Processing*, *Configuring a Step*.
- Markus Winand — [We need tool support for keyset pagination](https://use-the-index-luke.com/no-offset).
- Google SRE Book — [Data Processing Pipelines](https://sre.google/sre-book/data-processing-pipelines/).
- Martin Kleppmann — *Designing Data-Intensive Applications*, chương 10 (Batch Processing).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
