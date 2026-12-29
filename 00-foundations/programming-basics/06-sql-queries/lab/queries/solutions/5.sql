-- Câu 5. MỌI khách và số đơn của họ, kể cả khách chưa mua gì (0). Xếp theo mã khách.
-- Cột: name, orders
SELECT c.name, count(o.id) AS orders
FROM customer c
LEFT JOIN orders o ON o.customer_id = c.id
GROUP BY c.id, c.name
ORDER BY c.id;
