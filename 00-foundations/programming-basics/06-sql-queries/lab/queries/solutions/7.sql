-- Câu 7. Tên khách chưa từng có đơn PAID, xếp theo tên. Dùng NOT EXISTS.
-- Cột: name
SELECT c.name
FROM customer c
WHERE NOT EXISTS (SELECT 1 FROM orders o WHERE o.customer_id = c.id AND o.status = 'PAID')
ORDER BY c.name;
