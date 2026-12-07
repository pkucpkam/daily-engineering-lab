CREATE TABLE merchant_orders (
    id BIGINT PRIMARY KEY,
    merchant_id INT NOT NULL,
    status TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    total_cents BIGINT NOT NULL
);

INSERT INTO merchant_orders
SELECT g, 1 + (g % 50), CASE WHEN g % 3 = 0 THEN 'PAID' ELSE 'PENDING' END,
       NOW() + (g * INTERVAL '1 second'), 1000 + g
FROM generate_series(1, 80000) g;

CREATE INDEX idx_mo_covering ON merchant_orders (merchant_id, status, created_at DESC) INCLUDE (id, total_cents);
VACUUM ANALYZE merchant_orders;

EXPLAIN (ANALYZE, BUFFERS)
SELECT id, total_cents, created_at
FROM merchant_orders
WHERE merchant_id = 7 AND status = 'PAID'
ORDER BY created_at DESC
LIMIT 20;
