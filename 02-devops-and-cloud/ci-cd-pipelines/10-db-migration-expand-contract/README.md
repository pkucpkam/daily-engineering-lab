---
id: CICD-10
title: "Database migration an toàn (Flyway, expand-contract)"
domain: 02-devops-and-cloud/ci-cd-pipelines
phase: Y2Q2
kind: lesson
status: draft
prerequisites: [CICD-09]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CICD-10 · Database migration an toàn (Flyway, expand-contract)

> **TL;DR** — Trong lúc deploy, mã cũ và mã mới cùng dùng một schema. Vì vậy không bao giờ *đổi* schema; chỉ **thêm** (expand), chuyển dần (migrate), rồi mới **bỏ** (contract), qua nhiều lần deploy.
> - `RENAME COLUMN` chạy trong mili giây và làm sập mọi máy đang chạy mã cũ.
> - Nguy hiểm của `ALTER TABLE` thường không phải thời gian chạy mà là **hàng đợi khóa**: nó chờ một truy vấn dài, và mọi truy vấn khác chờ nó.
> - Luôn đặt `lock_timeout` cho migration, và thử lại.
> - Cập nhật dữ liệu lớn: theo lô, ngoài transaction của migration.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q2 |
| **Chủ đề** | CI/CD & Delivery |
| **Tiên quyết** | [CICD-09](../09-automated-rollback/README.md) |

**Phạm vi bắt buộc**
- migration versioned
- expand → migrate → contract
- zero-downtime rename column
- lock khi ALTER TABLE lớn

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Đổi tên cột không downtime thế nào? → §3.3
- ALTER TABLE trên bảng 50 triệu dòng khóa gì? → §3.4

**Ý tưởng lab / demo**
- Đổi tên cột qua 3 lần deploy không downtime

**Tài liệu gốc gợi ý**
- Continuous Delivery (Humble, Farley)
- GitHub Actions docs
- Jenkins docs
- Argo CD docs
- DORA research (dora.dev)

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1, E2, E3 | viết được các bước đổi tên cột từ trí nhớ |
| 2 (60') | §3.4–§6 | E4, E5 | nhìn một câu DDL nói được: khóa gì, quét bảng không, an toàn không |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | tái hiện được hàng đợi khóa và đổi tên cột với 0 lỗi |

**Hướng tiếp cận:** với mỗi migration, hỏi hai câu độc lập: *(1) mã đang chạy có sống được sau câu này không? (2) câu này giữ khóa gì, bao lâu?* Đạt một câu chưa đủ.

## 1. Vấn đề: tại sao phải biết cái này?

`ALTER TABLE orders RENAME COLUMN total TO total_amount`: 4 ms ở máy dev. Trên production: 6 pod đang chạy `SELECT total` lỗi đồng loạt trong 8 phút rolling. Và rollback không giúp gì, vì mã cũ chính là thứ đang hỏng.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** đổi số điện thoại. Không ai cắt số cũ ngày đầu. Bạn mở số mới, báo mọi người, nghe cả hai một thời gian, rồi mới hủy số cũ khi không còn ai gọi.

```mermaid
flowchart LR
    E["EXPAND<br/>thêm cột mới"] --> D1["Deploy 1<br/>ghi cả hai, đọc cũ"]
    D1 --> B["Backfill<br/>theo lô"]
    B --> D2["Deploy 2<br/>ghi cả hai, đọc mới"]
    D2 --> D3["Deploy 3<br/>chỉ dùng mới"]
    D3 --> C["CONTRACT<br/>xóa cột cũ"]
```
**Chỗ ẩn dụ không còn đúng:** người gọi nhầm số cũ chỉ phiền một chút. Mã cũ ghi vào cột đã xóa thì lỗi cả giao dịch, và dữ liệu lệch giữa hai cột không tự báo cho ai.

## 3. Cơ chế bên trong

### 3.1 Migration có phiên bản
Flyway đọc `V7__add_total_amount.sql`, ghi vào `flyway_schema_history` kèm checksum, chạy đúng một lần theo thứ tự.
- File đã chạy thì **không sửa**: checksum lệch, app không khởi động. Sửa sai bằng file mới.
- Trên PostgreSQL, mỗi migration nằm trong một transaction: lỗi giữa chừng là quay lại sạch. Ngoại lệ: `CREATE INDEX CONCURRENTLY` không chạy được trong transaction.
- Nhiều instance cùng khởi động: Flyway dùng khóa để chỉ một cái chạy.

**Chạy ở đâu?** Trong app lúc khởi động: tiện, nhưng migration dài làm probe giết pod, và app cần quyền DDL. Nên: một *bước riêng* trong pipeline (Job), chạy trước khi deploy, bằng user riêng có quyền DDL.

### 3.2 Quy tắc tương thích
| Thay đổi | Mã cũ còn sống? | Làm |
| :--- | :---: | :--- |
| Thêm bảng, thêm cột nullable hoặc có default | ✔ | một bước |
| Thêm cột `NOT NULL` không default | ✘ | thêm nullable → backfill → ràng buộc |
| Thêm index | ✔ | `CONCURRENTLY` |
| Đổi tên cột/bảng | ✘ | expand–contract |
| Đổi kiểu | ✘ thường | như đổi tên |
| Xóa cột | ✘ | mã thôi dùng → deploy → xóa |
| Thêm ràng buộc | tùy dữ liệu | `NOT VALID` → sửa dữ liệu → `VALIDATE` |

JPA/Hibernate liệt kê mọi cột đã ánh xạ trong mỗi `SELECT`: xóa cột mà entity cũ còn khai báo là lỗi *mọi* truy vấn của bảng, kể cả nơi không dùng cột đó.

### 3.3 Đổi tên cột không downtime thế nào?
Đổi `total` → `total_amount`:

| Bước | Schema | Mã | Lùi được về |
| :---: | :--- | :--- | :--- |
| 1 | thêm `total_amount` nullable | v1: chỉ `total` | luôn |
| 2 | | **v2:** ghi cả hai, đọc `total` | v1 |
| 3 | backfill dòng cũ theo lô; kiểm tra lệch = 0 | v2 | v1 |
| 4 | | **v3:** ghi cả hai, đọc `total_amount` | v2 |
| 5 | `total` cho phép NULL | **v4:** chỉ `total_amount` | v3, *nếu* dữ liệu mới của v4 được bù |
| 6 | xóa `total` | v4 | không lùi về trước v4 |

"Ba lần deploy" là v2, v3, v4. Vì sao không gộp?
- **Gộp v2 với v3** (đọc mới ngay): trong lúc rolling, pod v1 vẫn chỉ ghi `total`; pod mới đọc `total_amount` thấy NULL hoặc giá trị cũ.
- **Backfill trước khi mọi pod là v2:** v1 còn ghi thêm dòng thiếu sau khi backfill đã đi qua.
- **Xóa cột cùng lúc với v4:** pod v3 chưa tắt vẫn ghi vào nó.

Thay cho ghi hai lần trong mã: **trigger** đồng bộ hai cột. Bắt được cả script và hệ khác cùng ghi, đổi lại logic ẩn trong DB. Khi nhiều ứng dụng cùng ghi một bảng, trigger là lựa chọn đúng.

Và câu hỏi nên đặt trước tiên: *có đáng đổi tên không?* `@Column(name = "total")` với tên trường mới trong Java là miễn phí.

### 3.4 `ALTER TABLE` trên bảng 50 triệu dòng khóa gì?
Hầu hết `ALTER TABLE` lấy `ACCESS EXCLUSIVE`: chặn *tất cả*, kể cả `SELECT`. Câu hỏi là giữ bao lâu.

| Câu lệnh (PostgreSQL ≥ 12) | Khóa | Việc phải làm | 50 triệu dòng |
| :--- | :--- | :--- | :--- |
| `ADD COLUMN x int` | ACCESS EXCLUSIVE | sửa catalog | mili giây |
| `ADD COLUMN x int DEFAULT 0` | ACCESS EXCLUSIVE | sửa catalog (từ PG 11) | mili giây |
| `ADD COLUMN x … DEFAULT gen_random_uuid()` | ACCESS EXCLUSIVE | **viết lại bảng** (hàm volatile) | phút |
| `ALTER COLUMN TYPE bigint` từ int | ACCESS EXCLUSIVE | **viết lại bảng + index** | phút tới giờ |
| `ALTER COLUMN TYPE text` từ varchar | ACCESS EXCLUSIVE | catalog | mili giây |
| `SET NOT NULL` | ACCESS EXCLUSIVE | quét bảng, *trừ khi* đã có `CHECK (x IS NOT NULL)` hợp lệ | giây tới phút |
| `ADD CHECK … NOT VALID` | ACCESS EXCLUSIVE | catalog | mili giây |
| `VALIDATE CONSTRAINT` | SHARE UPDATE EXCLUSIVE | quét, *không* chặn đọc ghi | phút, êm |
| `CREATE INDEX` | SHARE | chặn **ghi** suốt lúc tạo | phút |
| `CREATE INDEX CONCURRENTLY` | SHARE UPDATE EXCLUSIVE | quét hai lần, không chặn | lâu hơn, êm |

**Hàng đợi khóa** là phần hay gây sự cố nhất:
```text
T1: báo cáo SELECT chạy 10 phút, giữ ACCESS SHARE
T2: ALTER TABLE ADD COLUMN xin ACCESS EXCLUSIVE → chờ T1
T3, T4, … mọi SELECT mới: không xung đột với T1, nhưng xung đột với T2 ĐANG CHỜ → xếp sau T2
→ bảng đứng hình 10 phút vì một câu lệnh "mất 2 ms"
```
Vì vậy: `SET lock_timeout = '2s'` trước DDL. Không lấy được khóa thì bỏ cuộc, nhả hàng đợi, thử lại sau. Nền tảng: [DB: khóa](../../../01-software-engineering/database/README.md).

### 3.5 Backfill
`UPDATE orders SET total_amount = total` một phát: khóa 50 triệu dòng tới khi commit, bảng phình gấp đôi (MVCC), WAL lớn làm replica trễ. Thay vào đó: theo lô vài nghìn dòng theo khóa chính, commit từng lô, nghỉ ngắn, theo dõi độ trễ replica, *chạy lại được* từ chỗ dừng. Không đặt trong Flyway: viết job riêng.

## 4. Code minh họa

### 4.1 Sai
```sql
-- V8: chạy cùng lúc với deploy bản mới
ALTER TABLE orders RENAME COLUMN total TO total_amount;
CREATE INDEX idx_orders_customer ON orders(customer_id);   -- chặn mọi INSERT vài phút
```

### 4.2 Đúng
```sql
-- V8__expand_total_amount.sql
SET LOCAL lock_timeout = '2s';
ALTER TABLE orders ADD COLUMN total_amount numeric(14,2);
```
```sql
-- V9__require_total_amount.sql, sau khi backfill xong
SET LOCAL lock_timeout = '2s';
ALTER TABLE orders ADD CONSTRAINT total_amount_nn CHECK (total_amount IS NOT NULL) NOT VALID;
```
```sql
-- V10: transaction khác, không chặn đọc ghi
ALTER TABLE orders VALIDATE CONSTRAINT total_amount_nn;
```
```sql
-- V11__customer_index.sql, kèm file V11__customer_index.sql.conf chứa: executeInTransaction=false
CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_orders_customer ON orders(customer_id);
```
`CONCURRENTLY` lỗi giữa chừng để lại index `INVALID`; `IF NOT EXISTS` sẽ thấy nó và *bỏ qua*. Kiểm tra `pg_index.indisvalid`, xóa rồi làm lại.

### 4.3 Backfill theo lô
```java
public final class TotalAmountBackfill {
    private static final int BATCH = 5_000;
    private static final String SQL = """
            WITH batch AS (
              SELECT id FROM orders WHERE id > ? ORDER BY id LIMIT ?
            ), updated AS (
              UPDATE orders o SET total_amount = o.total FROM batch b
              WHERE o.id = b.id AND o.total_amount IS DISTINCT FROM o.total
            )
            SELECT max(id) FROM batch""";

    public void run(Connection connection, long startAfterId) throws Exception {
        connection.setAutoCommit(true);                       // mỗi lô một transaction ngắn
        Long lastId = startAfterId;
        while (lastId != null) {
            try (PreparedStatement statement = connection.prepareStatement(SQL)) {
                statement.setLong(1, lastId);
                statement.setInt(2, BATCH);
                try (ResultSet row = statement.executeQuery()) {
                    row.next();
                    lastId = row.getObject(1, Long.class);    // null khi hết dòng
                }
            }
            if (lastId != null) System.out.println("done up to id " + lastId);   // dừng thì chạy tiếp từ đây
            Thread.sleep(50);                                 // nhường cho traffic thật và replica
        }
    }
}
```

### 4.4 Entity ở v2 và v3
```java
@Entity
class Order {
    @Column(name = "total")        private BigDecimal total;
    @Column(name = "total_amount") private BigDecimal totalAmount;

    void setTotal(BigDecimal value) { this.total = value; this.totalAmount = value; }   // một chỗ ghi duy nhất
    BigDecimal getTotal() { return total; }                                            // v3: return totalAmount
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `lock_timeout` 2 giây | tệ nhất là 2 giây chậm, không phải 10 phút | nhả hàng đợi khóa |
| `IS DISTINCT FROM` | chạy lại không làm phình bảng | bỏ qua dòng đã đúng |
| Kiểm tra lệch trước khi đọc cột mới | không ai thấy tổng tiền sai | `count(*) WHERE total IS DISTINCT FROM total_amount` = 0 |

### 4.5 Legacy corner
Oracle/DB2/SQL Server có luật khóa riêng: đọc tài liệu của phiên bản đang dùng, đừng suy từ PostgreSQL. Oracle DDL tự commit, nên migration nhiều câu lỗi giữa chừng để lại trạng thái dở. DB dùng chung cho nhiều ứng dụng cũ: trước khi xóa cột, tìm mọi người dùng (view, thủ tục, báo cáo, job); đổi tên cột thành `zz_total_20270101` trong một tuần ở môi trường thử là cách tìm nhanh.

## 5. Quan sát & đo đạc
```sql
SELECT pid, wait_event_type, state, now() - query_start AS age, pg_blocking_pids(pid) AS blocked_by, left(query, 60)
FROM pg_stat_activity WHERE datname = current_database() ORDER BY age DESC;
```
Trước DDL: có truy vấn nào quá 30 giây trên bảng đó không? Trong backfill: độ trễ replica, kích thước WAL, `n_dead_tup`.

Lint tự động: [squawk](https://squawkhq.com/) đọc file SQL trong PR và báo câu nguy hiểm.

## 6. Trade-offs & khi nào KHÔNG dùng
Sáu bước cho một cái tên là đắt: thường mất 1–2 tuần lịch. Có cửa sổ bảo trì chấp nhận được và bảng nhỏ: dừng 2 phút, đổi một phát, xong. Expand–contract dành cho hệ không được dừng.

Bảng vài nghìn dòng: thời gian khóa không đáng kể, nhưng *tương thích mã* vẫn nguyên vấn đề.

## 7. Cạm bẫy production
1. **DDL không có `lock_timeout`.**
2. **Trộn DDL và backfill trong một transaction** → giữ `ACCESS EXCLUSIVE` suốt backfill.
3. **Contract sớm** khi còn job đêm hoặc một service khác dùng cột cũ.
4. **Bước contract không bao giờ tới** → bảng đầy cột chết. Tạo ticket ngay từ bước expand.
5. **`ddl-auto: update`** của Hibernate ở production.
6. **"Undo migration"** để rollback: xóa cột vừa thêm là xóa dữ liệu vừa ghi. Đi tới, đừng đi lùi.
7. **PK `int` sắp hết** (2,1 tỉ): phát hiện lúc còn 1% thì không đủ thời gian. Theo dõi `max(id)`.

## 8. Liên hệ thực tế công việc
- Lấy ba migration gần nhất ở chỗ bạn, trả lời hai câu ở "Hướng tiếp cận". Cái nào sống sót nhờ may?

## 9. Self-check — Explain-back
1. Vì sao `RENAME` nhanh mà vẫn gây sự cố?
2. Các bước đổi tên cột, và vì sao không gộp đọc-mới với ghi-hai?
3. Hàng đợi khóa hình thành thế nào?
4. Ba bước thêm `NOT NULL` cho bảng lớn?
5. Vì sao không backfill trong Flyway?

## 10. Cheatsheet 1 trang
- Expand → ghi hai → backfill → đọc mới → thôi ghi cũ → contract.
- `lock_timeout`; `NOT VALID` + `VALIDATE`; `CONCURRENTLY`.
- Default hằng số: nhanh. Default volatile, đổi kiểu: viết lại bảng.
- Backfill theo lô, chạy lại được, ngoài migration.
- Xóa là lần deploy sau cùng.

## 11. Tài liệu tham khảo
- PostgreSQL: [ALTER TABLE](https://www.postgresql.org/docs/current/sql-altertable.html) · [Explicit Locking](https://www.postgresql.org/docs/current/explicit-locking.html) · [CREATE INDEX CONCURRENTLY](https://www.postgresql.org/docs/current/sql-createindex.html#SQL-CREATEINDEX-CONCURRENTLY).
- [Flyway docs](https://documentation.red-gate.com/flyway) · Fowler & Sadalage, [Evolutionary Database Design](https://martinfowler.com/articles/evodb.html) · [Parallel Change](https://martinfowler.com/bliki/ParallelChange.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CICD-11](../11-gitops-argocd/README.md)
