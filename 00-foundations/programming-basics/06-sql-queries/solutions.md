# BASE-06 · Đáp án — SQL cơ bản: SELECT, JOIN, GROUP BY

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Sai: `IS NULL`. (b) Sai: không có gì bảo đảm. (c) Sai: sau khi gom. (d) Đúng: khóa chính không bao giờ NULL và không có dòng ghép thiếu.
</details>

### E2
<details><summary>Xem đáp án</summary>

4 · 5 (thêm Dũng) · 16 (4 × 4).
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) WHERE. (b) HAVING. (c) HAVING. (d) WHERE.
</details>

### E4
<details><summary>Xem đáp án</summary>

`column "customer.name" must appear in the GROUP BY clause or be used in an aggregate function`. Một thành phố có nhiều tên, DB không biết lấy tên nào. Hai câu có thể đang muốn hỏi: "mỗi thành phố có bao nhiêu khách?" (bỏ `name`), hoặc "liệt kê khách theo thành phố" (bỏ `count`, dùng `ORDER BY city`).
</details>

### E5
<details><summary>Xem đáp án</summary>

Lời giải trong `lab/queries/solutions/`. Câu 6 hay sai ở chỗ quên lọc PAID: Bình có 700.000 từ đơn đã hủy. Câu 7 dùng `NOT IN` ở đây vẫn đúng vì `customer_id` là `NOT NULL`, nhưng đó là thói quen nguy hiểm.
</details>

### E6
<details><summary>Xem đáp án</summary>

```sql
SELECT m::date AS month, coalesce(sum(l.quantity * p.price), 0) AS revenue
FROM generate_series('2027-01-01'::date, '2027-03-01', interval '1 month') m
LEFT JOIN orders o ON o.ordered_on >= m AND o.ordered_on < m + interval '1 month' AND o.status = 'PAID'
LEFT JOIN order_line l ON l.order_id = o.id
LEFT JOIN product p ON p.id = l.product_id
GROUP BY m ORDER BY m;
```
Tháng 2: 350.000 + 44.000 = 394.000. Để `status = 'PAID'` ở `WHERE` thì tháng 3 biến mất.
</details>

### E7
<details><summary>Xem đáp án</summary>

```sql
WITH sold AS (
  SELECT c.city, p.name, sum(l.quantity) AS quantity
  FROM customer c JOIN orders o ON o.customer_id = c.id AND o.status = 'PAID'
  JOIN order_line l ON l.order_id = o.id JOIN product p ON p.id = l.product_id
  GROUP BY c.city, p.name)
SELECT DISTINCT ON (city) city, name, quantity FROM sold ORDER BY city, quantity DESC, name;
```
Bút: 10 (đơn 10) + 4 (đơn 13) = 14. Thêm `name` vào cuối `ORDER BY` để khi bằng nhau vẫn ra cùng kết quả.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** Phí ship nằm ở mức *đơn* nhưng bị cộng ở mức *dòng hàng*: đơn có 3 dòng thì cộng 3 lần. Con số 2,3 là số dòng hàng trung bình của mỗi đơn, tính có trọng số theo phí. Tiền hàng đúng vì nó vốn ở mức dòng. Hai khách trùng tên: gom theo `name` thay vì `id`. Khách chưa mua: `WHERE o.status` loại dòng NULL.

**2.**
```sql
WITH order_goods AS (
  SELECT l.order_id, sum(l.quantity * p.price) AS goods
  FROM order_line l JOIN product p ON p.id = l.product_id GROUP BY l.order_id)
SELECT c.id, c.name, coalesce(sum(o.shipping_fee), 0) AS shipping, coalesce(sum(g.goods), 0) AS goods
FROM customer c
LEFT JOIN orders o ON o.customer_id = c.id AND o.status = 'PAID'
LEFT JOIN order_goods g ON g.order_id = o.id
GROUP BY c.id, c.name;
```
Đơn chưa có dòng hàng: `g.goods` là NULL, `sum` bỏ qua, phí ship vẫn được tính.

**3.** `DISTINCT` bỏ các *giá trị* trùng, không phải các *đơn* trùng. Khách có hai đơn cùng phí 20.000 chỉ được tính 20.000. Con số trông hợp lý hơn nên khó bị phát hiện hơn.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. FROM, WHERE, GROUP BY, HAVING, SELECT, ORDER BY, LIMIT. Lúc `WHERE` chạy thì `SELECT` chưa đặt tên cột nào.
2. `JOIN` chỉ giữ cặp khớp; `LEFT JOIN` giữ mọi dòng trái, thiếu thì NULL. Điều kiện của bảng phải để trong `ON`, để ở `WHERE` sẽ loại các dòng NULL.
3. Khách chưa mua có một dòng toàn NULL ở phần đơn: `count(*)` đếm dòng đó, `count(o.id)` bỏ qua NULL.
4. So sánh với NULL ra "không biết", nên cả điều kiện không bao giờ đúng và kết quả rỗng. Dùng `NOT EXISTS`.
5. Một `JOIN` từ một sang nhiều làm nhân dòng trước khi `sum`: đếm số dòng trước và sau mỗi lần nối.
</details>
