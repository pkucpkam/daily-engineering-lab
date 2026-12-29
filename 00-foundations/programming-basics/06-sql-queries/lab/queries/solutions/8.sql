-- Câu 8. Mỗi khách có đơn: đơn gần nhất của họ. Xếp theo mã khách.
-- Cột: name, order_id
SELECT DISTINCT ON (c.id) c.name, o.id AS order_id
FROM customer c
JOIN orders o ON o.customer_id = c.id
ORDER BY c.id, o.ordered_on DESC;
