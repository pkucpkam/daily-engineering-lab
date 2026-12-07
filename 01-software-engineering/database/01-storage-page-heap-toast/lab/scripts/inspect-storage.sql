-- Run interactively against PostgreSQL 16 (docker compose up -d && docker exec -it db-01-postgres psql -U lab -d storage_lab)
CREATE EXTENSION IF NOT EXISTS pageinspect;

DROP TABLE IF EXISTS orders_demo;
CREATE TABLE orders_demo (id INT PRIMARY KEY, status TEXT, amount INT);
INSERT INTO orders_demo VALUES (1, 'PENDING', 100);

-- Inspect page 0 BEFORE update
SELECT lp, lp_flags, lp_len, t_xmin, t_xmax, t_ctid, t_infomask, t_infomask2
FROM heap_page_items(get_raw_page('orders_demo', 0));

UPDATE orders_demo SET status = 'PAID', amount = 250 WHERE id = 1;

-- Inspect page 0 AFTER update: old tuple marked with t_xmax & t_ctid=(0,2), new tuple appended at (0,2)!
SELECT lp, lp_flags, lp_len, t_xmin, t_xmax, t_ctid, t_infomask, t_infomask2
FROM heap_page_items(get_raw_page('orders_demo', 0));
