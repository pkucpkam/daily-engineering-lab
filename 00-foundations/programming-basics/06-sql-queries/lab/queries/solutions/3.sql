-- Câu 3. Mã đơn và tên khách của các đơn PAID, xếp theo mã đơn.
-- Cột: id, name
SELECT o.id, c.name
FROM orders o
JOIN customer c ON c.id = o.customer_id
WHERE o.status = 'PAID'
ORDER BY o.id;
