---
id: BASE-06
title: "SQL cơ bản: SELECT, JOIN, GROUP BY"
domain: 00-foundations/programming-basics
phase: Q0
kind: lesson
status: draft
prerequisites: [BASE-03]
related_lessons: [BASE-03, BASE-07, DB-03, DB-06]
related_existing: []
last_updated: 2026-12-29
---

# BASE-06 · SQL cơ bản: SELECT, JOIN, GROUP BY

> **TL;DR** — Trong SQL bạn mô tả **kết quả**, database tự tìm cách lấy.
> - Đọc câu lệnh theo thứ tự nó chạy: `FROM → WHERE → GROUP BY → HAVING → SELECT → ORDER BY`.
> - `JOIN` nhân dòng. Sai số tiền thường do một lần nhân mà bạn không để ý.
> - `LEFT JOIN` giữ cả bên trái không có đôi. Điều kiện đặt sai chỗ là mất chúng.
> - `NULL` nghĩa là "không biết". So sánh gì với nó cũng ra "không biết".

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Quý 0 · Nhập môn |
| **Chủ đề** | Nhập môn lập trình Java & Backend |
| **Tiên quyết** | [BASE-03](../03-collections/README.md) |

**Phạm vi bắt buộc**
- SELECT, WHERE, ORDER BY, LIMIT
- JOIN, LEFT JOIN
- GROUP BY, HAVING, hàm gộp
- NULL, EXISTS, dòng mới nhất của mỗi nhóm

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Câu lệnh chạy theo thứ tự nào, vì sao không dùng được tên cột mới trong WHERE? → §3.1
- Khi nào dùng LEFT JOIN thay cho JOIN? → §3.3
- Vì sao `NOT IN` có thể trả về rỗng dù dữ liệu có? → §3.5
- WHERE và HAVING khác nhau thế nào? → §3.4

**Ý tưởng lab / demo**
- Tám câu hỏi trên một cửa hàng nhỏ, chạy trên PostgreSQL thật, tự chấm

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (4 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | [lab/](./lab/README.md) câu 1, 2; E1 | |
| 2 (75') | §3.3 | câu 3, 5; E2 | vẽ được kết quả JOIN trên giấy |
| 3 (75') | §3.4 | câu 4, 6; E3 | giải thích được WHERE khác HAVING |
| 4 (90') | §3.5–§8 | câu 7, 8; E5–E8 | cả 8 câu xanh |

**Hướng tiếp cận:** trước khi viết, vẽ *bảng kết quả* mong muốn: mỗi dòng là một cái gì? Một khách, một đơn, hay một dòng hàng? Trả lời được câu đó là xong một nửa.

## 1. Vấn đề: tại sao phải biết cái này?

"Mỗi khách đã mua bao nhiêu tiền?" Viết bằng Java: đọc bốn bảng vào bộ nhớ, dựng ba `Map`, cộng dồn. Với 5 triệu đơn thì máy hết bộ nhớ. Viết bằng SQL: tám dòng, và DB chỉ gửi về kết quả.

Hầu như mọi hệ nghiệp vụ dựa trên một DB quan hệ. SQL cũng là kỹ năng ít lỗi thời nhất trong nghề: cú pháp trong bài này đã dùng được mấy chục năm.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** các bảng tính có kỷ luật. Mỗi bảng nói về *một loại* thứ, mỗi dòng một thứ, và các bảng trỏ sang nhau bằng mã.

```mermaid
erDiagram
    customer ||--o{ orders : "đặt"
    orders ||--|{ order_line : "gồm"
    product ||--o{ order_line : "xuất hiện trong"
    customer { int id  text name  text city }
    orders { int id  int customer_id  date ordered_on  text status }
    order_line { int order_id  int product_id  int quantity }
    product { int id  text name  bigint price }
```

**Chỗ ẩn dụ không còn đúng:** bảng tính có thứ tự dòng. Bảng SQL **không có**. Không viết `ORDER BY` thì thứ tự có thể đổi bất cứ lúc nào, kể cả khi hôm nay trông đúng.

## 3. Cơ chế bên trong

Dữ liệu trong ví dụ là của lab: An và Chi ở Hà Nội, Bình ở Đà Nẵng, Dũng chưa có thành phố và chưa mua gì.

### 3.1 Thứ tự chạy
```sql
SELECT city, count(*) AS total     -- 5. chọn cột
FROM customer                      -- 1. lấy bảng
WHERE city IS NOT NULL             -- 2. lọc dòng
GROUP BY city                      -- 3. gom nhóm
HAVING count(*) > 1                -- 4. lọc nhóm
ORDER BY total DESC                -- 6. sắp xếp
LIMIT 10;                          -- 7. cắt
```
`WHERE` chạy trước `SELECT`, nên `WHERE total > 1` báo cột không tồn tại. Đây là *thứ tự về ý nghĩa*; bên trong DB được phép làm khác miễn cùng kết quả ([DB-06](../../../01-software-engineering/database/06-explain-analyze-planner/README.md)).

### 3.2 Lọc
`=`, `<>`, `>=`, `BETWEEN a AND b` (gồm cả hai đầu), `IN (…)`, `LIKE 'An%'`. Chuỗi dùng nháy **đơn**; nháy kép là tên cột. `AND` tính trước `OR`: `a OR b AND c` là `a OR (b AND c)`. Có cả hai thì viết ngoặc.

### 3.3 JOIN
```sql
SELECT o.id, c.name
FROM orders o
JOIN customer c ON c.id = o.customer_id;
```
Với mỗi đơn, tìm khách có mã khớp và ghép thành một dòng. **Một dòng bên trái khớp ba dòng bên phải thì ra ba dòng.** Đây là nguồn của phần lớn báo cáo sai: nối `orders` với `order_line` rồi `sum(orders.shipping_fee)`, phí ship bị cộng theo số *dòng hàng*.

`JOIN` bỏ những dòng không có đôi: Dũng biến mất. `LEFT JOIN` giữ mọi dòng bên trái, chỗ thiếu điền `NULL`:
```sql
SELECT c.name, count(o.id) AS orders
FROM customer c
LEFT JOIN orders o ON o.customer_id = c.id
GROUP BY c.id, c.name;             -- Dũng: 0
```
Hai bẫy, cả hai có trong lab và **không báo lỗi gì**:
- `count(*)` đếm dòng, mà Dũng có một dòng toàn NULL, nên ra 1. `count(o.id)` chỉ đếm giá trị khác NULL, ra 0.
- Thêm `WHERE o.status = 'PAID'` thì dòng của Dũng (status là NULL) bị loại, `LEFT JOIN` thành `JOIN`. Điều kiện về bảng bên phải phải nằm trong `ON`.

### 3.4 Gom nhóm
`GROUP BY customer_id` gộp các dòng cùng khách thành một. Cột trong `SELECT` khi đó phải là cột đang gom, hoặc nằm trong hàm gộp (`sum`, `count`, `avg`, `min`, `max`). Nếu không, DB không biết lấy giá trị của dòng nào, và PostgreSQL báo lỗi.

`WHERE` lọc *dòng, trước khi gom*. `HAVING` lọc *nhóm, sau khi gom*. "Đơn PAID của khách có tổng từ 100.000": `PAID` ở `WHERE`, tổng ở `HAVING`.

### 3.5 NULL
`NULL` là "không biết". `city = NULL` không phải đúng, cũng không phải sai: nó là *không biết*, và `WHERE` chỉ giữ dòng *đúng*. Viết `city IS NULL`.

Bẫy nặng nhất: `id NOT IN (1, NULL)` nghĩa là "khác 1 **và** khác không-biết", nên không bao giờ đúng: trả về rỗng. Danh sách đến từ truy vấn con có một NULL là mất hết. Dùng `NOT EXISTS`:
```sql
SELECT c.name FROM customer c
WHERE NOT EXISTS (SELECT 1 FROM orders o WHERE o.customer_id = c.id AND o.status = 'PAID');
```

### 3.6 Dòng mới nhất của mỗi nhóm
Câu hỏi gặp hằng tuần: đơn gần nhất của mỗi khách. PostgreSQL có cách ngắn:
```sql
SELECT DISTINCT ON (c.id) c.name, o.id
FROM customer c JOIN orders o ON o.customer_id = c.id
ORDER BY c.id, o.ordered_on DESC;
```
Cách chạy được trên mọi DB: `row_number() OVER (PARTITION BY customer_id ORDER BY ordered_on DESC)` rồi lấy các dòng có số 1.

### 3.7 Sửa dữ liệu
`INSERT`, `UPDATE … WHERE`, `DELETE … WHERE`. Quên `WHERE` là sửa **cả bảng**. Thói quen cứu mạng: viết `SELECT` với đúng `WHERE` đó trước, xem số dòng, rồi mới đổi thành `UPDATE`, trong một transaction ([BASE-07](../07-tables-transactions-jdbc/README.md)).

## 4. Code minh họa

### 4.1 Sai
```sql
SELECT c.name, sum(o.shipping_fee), sum(l.quantity * p.price)
FROM customer c, orders o, order_line l, product p     -- quên một điều kiện nối là nhân cả hai bảng
WHERE …
```

### 4.2 Đúng
Viết `JOIN … ON` để mỗi bảng đi kèm điều kiện của nó. Khi cần cộng ở hai mức khác nhau (phí theo đơn, tiền theo dòng hàng), gộp riêng từng mức trong một CTE rồi mới nối:
```sql
WITH line_total AS (SELECT order_id, sum(quantity) AS items FROM order_line GROUP BY order_id)
SELECT o.id, t.items FROM orders o JOIN line_total t ON t.order_id = o.id;
```

### 4.3 Legacy corner
Oracle cũ viết nối ngoài bằng `(+)`: `o.customer_id(+) = c.id` là `LEFT JOIN`. Oracle còn coi chuỗi rỗng `''` là `NULL`. MySQL đời cũ cho phép `SELECT` cột không gom nhóm và trả giá trị tùy ý.

## 5. Quan sát & đo đạc

Ba phép thử trước khi tin một con số:
1. Đếm số dòng trước và sau mỗi `JOIN`. Tăng ngoài dự kiến là đang nhân.
2. Tổng của báo cáo so với `SELECT sum(…)` trên bảng gốc, không nối gì.
3. Chọn một khách, tính tay.

## 6. Trade-offs & khi nào KHÔNG dùng

| Làm ở SQL | Làm ở Java |
| :--- | :--- |
| lọc, nối, cộng, sắp xếp trên nhiều dòng | quy tắc nghiệp vụ nhiều nhánh |
| lấy đúng cột và dòng cần | định dạng để hiển thị |

`SELECT *` tiện khi khám phá, không dùng trong code: thêm một cột 5 MB là mọi truy vấn chậm theo.

## 7. Cạm bẫy production

1. **Doanh thu gấp ba** → `JOIN` nhân dòng → gộp trước, nối sau.
2. **Khách mới không hiện trong báo cáo** → `JOIN` thay vì `LEFT JOIN`, hoặc điều kiện ở `WHERE`.
3. **Trang 2 lặp lại dòng của trang 1** → `LIMIT` không có `ORDER BY` trên cột duy nhất → thêm `id` vào cuối `ORDER BY`.
4. **`UPDATE` cả bảng** → quên `WHERE` → `SELECT` trước, làm trong transaction.

## 8. Liên hệ thực tế công việc

Lấy một báo cáo ở công ty và viết câu trả lời cho: *mỗi dòng của nó là một cái gì?* Tìm chỗ có `JOIN` từ một sang nhiều rồi `sum`. Chạy trên DB thử nghiệm, không chạy trên production.

## 9. Self-check — Explain-back

1. Kể thứ tự chạy của một câu `SELECT` đầy đủ. Vì sao không dùng tên cột đặt ở `SELECT` trong `WHERE`?
2. `JOIN` và `LEFT JOIN` khác nhau thế nào? Điều kiện của bảng bên phải đặt ở đâu?
3. Vì sao `count(*)` và `count(o.id)` ra khác nhau với khách chưa mua gì?
4. Vì sao `NOT IN` nguy hiểm khi danh sách có `NULL`?
5. Báo cáo doanh thu ra gấp đôi thực tế. Bạn kiểm gì đầu tiên?

## 10. Cheatsheet 1 trang

- FROM → WHERE → GROUP BY → HAVING → SELECT → ORDER BY → LIMIT.
- "Kể cả chưa có" → `LEFT JOIN` + `count(cột bên phải)`.
- "Chưa từng" → `NOT EXISTS`.
- `IS NULL`, không `= NULL`.
- Không `ORDER BY` thì không có thứ tự.
- Trước `UPDATE`/`DELETE`: `SELECT` cùng `WHERE`.

## 11. Tài liệu tham khảo

- [PostgreSQL Tutorial](https://www.postgresql.org/docs/17/tutorial.html), chương 2 và 3. [SELECT](https://www.postgresql.org/docs/17/sql-select.html).
- [Use The Index, Luke](https://use-the-index-luke.com/): đọc sau, khi tới [DB-03](../../../01-software-engineering/database/03-btree-index-internals/README.md).
- [PostgreSQL Exercises](https://pgexercises.com/): bài tập có chấm.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
