---
id: BASE-07
title: "Thiết kế bảng, transaction và JDBC"
domain: 00-foundations/programming-basics
phase: Q0
kind: lesson
status: draft
prerequisites: [BASE-05, BASE-06]
related_lessons: [BASE-05, BASE-06, DB-10, DB-14, SEC-04, ARCH-03]
related_existing: []
last_updated: 2026-12-29
---

# BASE-07 · Thiết kế bảng, transaction và JDBC

> **TL;DR** — Bảng tốt làm cho dữ liệu sai **không ghi vào được**.
> - Mỗi sự thật nằm ở đúng một chỗ. Hai chỗ thì sớm muộn cũng khác nhau.
> - Khóa chính, khóa ngoại, `NOT NULL`, `UNIQUE`, `CHECK`: để DB giữ luật, kể cả khi code quên.
> - Transaction: các câu lệnh cùng xong hoặc cùng không có.
> - Java nói chuyện với DB qua JDBC. Dữ liệu đi qua dấu `?`, không bao giờ nối vào chuỗi SQL.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Quý 0 · Nhập môn |
| **Chủ đề** | Nhập môn lập trình Java & Backend |
| **Tiên quyết** | [BASE-05](../05-maven-and-first-tests/README.md), [BASE-06](../06-sql-queries/README.md) |

**Phạm vi bắt buộc**
- thiết kế bảng, quan hệ, chuẩn hóa vừa đủ
- ràng buộc
- transaction, commit, rollback
- JDBC, PreparedStatement, SQL injection

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Tách bảng tới đâu là đủ? → §3.1
- Code đã kiểm rồi, vì sao DB còn phải kiểm? → §3.2
- Chương trình chết giữa hai câu UPDATE thì sao? → §3.3
- Nối chuỗi vào SQL nguy hiểm thế nào, dấu ? chặn ra sao? → §3.5

**Ý tưởng lab / demo**
- Chuyển tiền giữa hai ví, có và không có transaction; tấn công bằng một ô nhập liệu

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (3–4 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (75') | §1–§3.2 | E1–E3 | chỉ ra được chỗ lặp trong một bảng xấu |
| 2 (75') | §3.3–§3.4 | [lab/](./lab/README.md) bước 1, 2 | nói được tiền biến đi đâu khi không có transaction |
| 3 (90') | §3.5–§4 | lab bước 3, E5, E6 | viết được một hàm JDBC từ đầu |
| 4 (90') | §5–§8 | E7, E8 | |

**Hướng tiếp cận:** với mỗi luật nghiệp vụ, hỏi: *nếu ngày mai có người viết thẳng SQL vào DB, luật này còn đứng không?*

## 1. Vấn đề: tại sao phải biết cái này?

Chuyển 30 đồng từ An sang Bình là hai câu `UPDATE`. Trong lab, câu thứ hai hỏng. Không có transaction: An còn 70, Bình vẫn 0. **30 đồng biến mất**, không có lỗi nào trong DB, và không ai biết cho tới khi An hỏi.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** transaction là viết bằng bút chì. Viết nháp mọi thay đổi, xem lại, rồi tô mực một lần (`COMMIT`) hoặc tẩy sạch (`ROLLBACK`). Người khác chỉ thấy phần đã tô mực.

```mermaid
sequenceDiagram
    participant J as Java
    participant D as PostgreSQL
    J->>D: BEGIN (setAutoCommit(false))
    J->>D: UPDATE ví An −30
    J->>D: UPDATE ví "không có ai" +30 → 0 dòng
    J->>D: ROLLBACK
    Note over D: An vẫn 100
```

**Chỗ ẩn dụ không còn đúng:** nhiều người cùng viết một lúc trên cùng trang giấy. Khi đó ai thấy gì là câu chuyện dài hơn: [DB-10](../../../01-software-engineering/database/10-isolation-levels-anomalies/README.md).

## 3. Cơ chế bên trong

### 3.1 Tách bảng
Bảng một-cho-tất-cả:

| order_id | customer | phone | product | price |
| :--- | :--- | :--- | :--- | ---: |
| 1 | An | 0901 | Bút | 5.000 |
| 1 | An | 0901 | Vở | 12.000 |
| 2 | An | **0902** | Balo | 350.000 |

An có hai số điện thoại. Số nào đúng? Không ai biết. Muốn đổi số phải sửa mọi dòng. Khách chưa mua gì thì không có chỗ ghi.

Quy tắc: mỗi bảng nói về **một loại thứ**; mỗi cột nói về *đúng thứ đó*. Số điện thoại nói về khách, vậy nó ở bảng `customer`. Quan hệ một–nhiều: bên "nhiều" giữ khóa ngoại. Nhiều–nhiều: thêm bảng nối (`order_line`).

**Khi nào được lặp?** Khi nó là *sự thật khác*. Giá trong `order_line` là giá *lúc mua*, không phải giá hiện tại. Không chép giá sang đó thì đổi bảng giá là đổi luôn hóa đơn năm ngoái.

### 3.2 Ràng buộc
```sql
CREATE TABLE orders (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  customer_id bigint NOT NULL REFERENCES customer(id),
  code        text   NOT NULL UNIQUE,
  total       bigint NOT NULL CHECK (total >= 0),
  created_at  timestamptz NOT NULL DEFAULT now()
);
```
Code kiểm để *báo lỗi đẹp*. DB kiểm để *chắc chắn*. Chỉ dựa vào code thì hỏng theo ba đường: script sửa tay, một ứng dụng thứ hai, và hai request cùng lúc (cả hai hỏi "mã này có chưa?", cả hai thấy chưa, cả hai ghi). Chỉ DB nhìn thấy tất cả.

Trong lab, rút 101 khi có 100: `CHECK (balance >= 0)` từ chối, transaction rollback, số dư còn nguyên.

Chọn kiểu: tiền là `bigint` (đồng) hoặc `numeric`; thời điểm là `timestamptz`; không dùng `text` cho ngày.

### 3.3 Transaction
Bốn điều một transaction hứa, viết tắt ACID: **A**tomic (cùng xong hoặc cùng không), **C**onsistent (ràng buộc luôn đúng), **I**solated (người khác không thấy phần dở dang), **D**urable (commit rồi thì mất điện vẫn còn).

Nếu tiến trình chết trước `COMMIT`, DB tự bỏ phần dở. Mặc định JDBC ở chế độ *autocommit*: **mỗi câu là một transaction riêng**. Đó là lý do bản không có `setAutoCommit(false)` làm mất tiền.

### 3.4 JDBC
```java
try (Connection connection = dataSource.getConnection();
     PreparedStatement statement = connection.prepareStatement("SELECT balance FROM wallet WHERE owner = ?")) {
    statement.setString(1, owner);                    // đếm từ 1
    try (ResultSet row = statement.executeQuery()) {
        return row.next() ? Optional.of(row.getLong("balance")) : Optional.empty();
    }
}
```
- `Connection` là đường dây tới DB, mở rất tốn, nên ứng dụng dùng chung một **pool**. Quên đóng là không trả lại: vài chục lần như thế là cả ứng dụng đứng chờ ([DB-14](../../../01-software-engineering/database/14-connection-pool-sizing/README.md)).
- `executeUpdate()` trả **số dòng bị đổi**. Lab kiểm `!= 1` để phát hiện ví không tồn tại: `UPDATE` không khớp dòng nào *không phải là lỗi* đối với DB.

### 3.5 SQL injection
```java
"SELECT count(*) FROM wallet WHERE owner = '" + typed + "'"
```
Người dùng gõ `x' OR '1'='1`. Câu lệnh thành `WHERE owner = 'x' OR '1'='1'`, đúng với mọi dòng: lab trả về **2**, toàn bộ bảng. Dữ liệu đã trở thành mã lệnh.

Với `?`, câu lệnh và dữ liệu đi *riêng*. DB phân tích câu lệnh trước, rồi mới điền giá trị; giá trị có dấu nháy hay chữ `OR` cũng chỉ là chữ. Cùng chuỗi đó cho ra: không tìm thấy ai. Tên bảng và tên cột không dùng `?` được: chọn từ danh sách cho phép ([SEC-04](../../../01-software-engineering/security/04-injection-xss-csrf/README.md)).

### 3.6 Đổi cấu trúc bảng
Đừng chạy `ALTER TABLE` bằng tay trên từng máy. Viết thành file đánh số (`V2__add_phone.sql`), để công cụ như Flyway chạy theo thứ tự và ghi nhớ đã chạy tới đâu.

## 4. Code minh họa

### 4.1 Sai
```java
Statement s = connection.createStatement();
s.executeUpdate("UPDATE wallet SET balance = balance - " + amount + " WHERE owner = '" + from + "'");
s.executeUpdate("UPDATE wallet SET balance = balance + " + amount + " WHERE owner = '" + to + "'");
```
Ba lỗi: không transaction, nối chuỗi, không kiểm số dòng bị đổi.

### 4.2 Đúng
[WalletRepository.java](./lab/src/main/java/lab/basics/WalletRepository.java).

### 4.3 Legacy corner
JDBC trong bài chạy y nguyên trên Java 7, và hệ JBoss cũ vẫn viết như vậy. Trong app server, connection lấy từ `DataSource` tra bằng JNDI. Nếu có EJB hoặc `@Transactional`, *đừng* tự gọi `commit()`: container đang quản lý transaction rồi.

## 5. Quan sát & đo đạc

- `duplicate key value violates unique constraint "orders_code_key"`: tên ràng buộc cho biết luật nào vỡ. Đặt tên rõ ràng thì thông báo tự giải thích.
- Tổng tiền mọi ví trước và sau một loạt chuyển phải bằng nhau. Phép kiểm một dòng, bắt được cả lớp lỗi.

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì |
| :--- | :--- | :--- |
| JDBC thuần | thấy hết, kiểm soát hết | dài dòng |
| `JdbcClient` của Spring | ngắn, vẫn là SQL | thêm Spring |
| JPA/Hibernate | ít code cho CRUD | nhiều phép thuật; học sau, [ARCH-12](../../../01-software-engineering/backend-architecture/12-jpa-hibernate-internals/README.md) |

Tách bảng quá mức cũng dở: 12 lần nối để hiện một màn hình. Bắt đầu bằng "mỗi sự thật một chỗ", chỉ lặp khi đo thấy cần.

## 7. Cạm bẫy production

1. **Tiền biến mất** → hai `UPDATE` không chung transaction.
2. **Hai khách cùng email** → chỉ kiểm bằng code → `UNIQUE`, rồi bắt lỗi trùng để báo đẹp.
3. **Lộ cả bảng khách hàng** → nối chuỗi → `?`.
4. **Hóa đơn cũ đổi giá** → chỉ lưu mã sản phẩm → lưu giá lúc mua.
5. **Ứng dụng đứng sau vài giờ** → quên đóng connection khi có lỗi → `try-with-resources`.

## 8. Liên hệ thực tế công việc

Chọn một bảng ở công ty, xem cấu trúc của nó. Với ba cột quan trọng nhất: giá trị vô lý nào hiện vẫn ghi vào được? Viết ràng buộc cho từng cái, và một câu `SELECT` tìm xem đã có dòng nào vi phạm chưa.

## 9. Self-check — Explain-back

1. Vì sao không để số điện thoại khách trong bảng đơn hàng, mà lại để giá sản phẩm trong dòng đơn hàng?
2. Code đã kiểm trùng email. Vì sao vẫn cần `UNIQUE` ở DB?
3. Autocommit là gì, và nó làm mất tiền thế nào khi chuyển khoản?
4. Dấu `?` chặn SQL injection bằng cách nào?
5. `UPDATE` không tìm thấy dòng nào thì DB báo gì? Code nên làm gì?

## 10. Cheatsheet 1 trang

- Mỗi sự thật một chỗ. Giá lúc mua là sự thật riêng.
- `NOT NULL` là mặc định; cho phép NULL phải có lý do.
- `setAutoCommit(false)` → làm → `commit`; lỗi thì `rollback` rồi ném tiếp.
- Luôn `PreparedStatement`, luôn `try (…)`.
- Kiểm số dòng `executeUpdate` trả về.

## 11. Tài liệu tham khảo

- PostgreSQL: [Constraints](https://www.postgresql.org/docs/17/ddl-constraints.html), [Transactions](https://www.postgresql.org/docs/17/tutorial-transactions.html).
- [JDBC Basics](https://docs.oracle.com/javase/tutorial/jdbc/basics/index.html).
- OWASP: [SQL Injection Prevention](https://cheatsheetseries.owasp.org/cheatsheets/SQL_Injection_Prevention_Cheat_Sheet.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
