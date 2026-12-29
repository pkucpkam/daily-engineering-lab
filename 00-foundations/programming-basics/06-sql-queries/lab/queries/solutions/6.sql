-- Câu 6. Doanh thu đơn PAID theo khách, chỉ lấy khách từ 100.000 trở lên, cao nhất trước.
-- Cột: name, revenue
SELECT c.name, sum(l.quantity * p.price) AS revenue
FROM customer c
JOIN orders o ON o.customer_id = c.id
JOIN order_line l ON l.order_id = o.id
JOIN product p ON p.id = l.product_id
WHERE o.status = 'PAID'
GROUP BY c.id, c.name
HAVING sum(l.quantity * p.price) >= 100000
ORDER BY revenue DESC;
