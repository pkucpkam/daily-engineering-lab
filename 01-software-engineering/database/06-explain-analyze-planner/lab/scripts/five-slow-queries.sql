DROP TABLE IF EXISTS planner_orders;
DROP TABLE IF EXISTS planner_customers;

CREATE TABLE planner_customers (
    id BIGINT PRIMARY KEY,
    email TEXT NOT NULL,
    tier TEXT NOT NULL
);

CREATE TABLE planner_orders (
    id BIGINT PRIMARY KEY,
    customer_id BIGINT NOT NULL REFERENCES planner_customers(id),
    status TEXT NOT NULL,
    total_cents INT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    note TEXT NOT NULL
);

INSERT INTO planner_customers
SELECT g, 'User' || g || '@Example.com', CASE WHEN g <= 100 THEN 'VIP' ELSE 'STANDARD' END
FROM generate_series(1, 20000) g;

INSERT INTO planner_orders
SELECT g,
       (g % 20000) + 1,
       CASE WHEN g % 20 = 0 THEN 'PAID' ELSE 'ARCHIVED' END,
       (g % 500) * 100,
       TIMESTAMPTZ '2026-01-01 00:00:00Z' + (g || ' seconds')::INTERVAL,
       repeat('n', 80)
FROM generate_series(1, 80000) g;

-- Join algorithms showcase
ANALYZE planner_customers;
ANALYZE planner_orders;

CREATE INDEX idx_orders_cust ON planner_orders (customer_id);
CREATE INDEX idx_cust_tier ON planner_customers (tier);

-- 1) Nested Loop (small outer LIMIT 10 -> indexed inner PK lookup)
EXPLAIN (ANALYZE, BUFFERS)
SELECT o.id, c.email FROM planner_orders o JOIN planner_customers c ON c.id = o.customer_id WHERE o.id <= 10;

-- 2) Hash Join (large unfiltered equi-join)
EXPLAIN (ANALYZE, BUFFERS)
SELECT c.tier, COUNT(*) FROM planner_orders o JOIN planner_customers c ON c.id = o.customer_id GROUP BY c.tier;

-- 3) Merge Join (pre-sorted via PK + idx_orders_cust or explicit sort)
SET enable_hashjoin = off;
EXPLAIN (ANALYZE, BUFFERS)
SELECT o.id, c.tier FROM planner_orders o JOIN planner_customers c ON c.id = o.customer_id ORDER BY c.id LIMIT 500;
RESET enable_hashjoin;

-- 5 slow queries -> fixes: see SlowQueryFixes.java / README.md
EXPLAIN (ANALYZE, BUFFERS) SELECT id, email FROM planner_customers WHERE lower(email) = 'user42@example.com';
EXPLAIN (ANALYZE, BUFFERS) SELECT id, created_at FROM planner_orders WHERE status = 'PAID' ORDER BY created_at DESC LIMIT 20;
EXPLAIN (ANALYZE, BUFFERS) SELECT id, created_at FROM planner_orders ORDER BY created_at, id OFFSET 70000 LIMIT 20;
