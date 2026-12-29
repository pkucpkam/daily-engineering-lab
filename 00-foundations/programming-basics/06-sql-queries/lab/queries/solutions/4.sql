-- Câu 4. Tổng tiền từng đơn, xếp theo mã đơn.
-- Cột: order_id, total
SELECT l.order_id, sum(l.quantity * p.price) AS total
FROM order_line l
JOIN product p ON p.id = l.product_id
GROUP BY l.order_id
ORDER BY l.order_id;
