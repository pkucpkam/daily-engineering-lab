# BASE-06 · Bài tập — SQL cơ bản: SELECT, JOIN, GROUP BY

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Đúng hay sai?
(a) `WHERE city = NULL` tìm người chưa có thành phố. (b) Không có `ORDER BY` thì ra theo thứ tự thêm vào. (c) `HAVING` lọc trước khi gom. (d) `count(*)` luôn bằng `count(id)` khi `id` là khóa chính của bảng duy nhất trong `FROM`.

### E2. Bao nhiêu dòng?
Khách: 4 dòng. Đơn: An 2, Bình 1, Chi 1. `customer JOIN orders` ra mấy dòng? `customer LEFT JOIN orders`? `customer, orders` không điều kiện?

### E3. WHERE hay HAVING?
(a) Đơn năm 2027. (b) Khách có hơn 5 đơn. (c) Thành phố có doanh thu trung bình trên 1 triệu. (d) Đơn đã thanh toán.

### E4. Tìm lỗi
`SELECT city, name, count(*) FROM customer GROUP BY city;` Báo lỗi gì, vì sao? Bạn có thể đang muốn hỏi hai câu khác nhau nào?

## 🟡 L2 — Apply

### E5. Hoàn thành lab
- [ ] Tám file trong `queries/start/` đều xanh với `mvn test -Dqueries=start`.

<details><summary>💡 Hint</summary>Câu 5: viết `LEFT JOIN` không gom trước, nhìn dòng của Dũng, rồi mới gom.</details>

### E6. Doanh thu theo tháng
Trên dữ liệu lab: doanh thu đơn PAID theo tháng, kể cả tháng không có đơn nào trong quý 1/2027.
- [ ] Ra ba dòng: tháng 1 là 110.000, tháng 2 là 394.000, tháng 3 là 0.

<details><summary>💡 Hint</summary>`generate_series('2027-01-01'::date, '2027-03-01', interval '1 month')` cho ra ba tháng để `LEFT JOIN`. `coalesce(x, 0)` đổi NULL thành 0.</details>

### E7. Sản phẩm bán chạy nhất mỗi thành phố
- [ ] Hà Nội: Bút (14 cái). Đà Nẵng không có dòng nào nếu chỉ tính đơn PAID.

<details><summary>💡 Hint</summary>Gom theo thành phố và sản phẩm trong một CTE, rồi `DISTINCT ON (city)`.</details>

## 🔴 L3 — Deep

### E8. Báo cáo gấp 2,3 lần
```sql
SELECT c.name, sum(o.shipping_fee) AS shipping, sum(l.quantity * p.price) AS goods
FROM customer c
LEFT JOIN orders o ON o.customer_id = c.id
LEFT JOIN order_line l ON l.order_id = o.id
LEFT JOIN product p ON p.id = l.product_id
WHERE o.status = 'PAID'
GROUP BY c.name;
```
Kế toán: tiền hàng đúng, phí ship gấp 2,3 lần. Hai khách tên "Nguyễn Văn An" bị gộp. Khách chưa mua không hiện.
1. Giải thích từng triệu chứng. Con số 2,3 nói lên điều gì?
2. Viết lại câu lệnh.
3. Người khác đề nghị `sum(DISTINCT o.shipping_fee)`. Vì sao nó cho số đẹp hơn mà vẫn sai?
- [ ] Bản mới đúng cả khi một đơn chưa có dòng hàng nào.

## 🏆 Challenge
Làm hết mục Joins và Aggregation trên [pgexercises.com](https://pgexercises.com/).

---
➡️ Đáp án: [solutions.md](./solutions.md)
