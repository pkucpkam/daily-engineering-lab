CREATE EXTENSION IF NOT EXISTS pgstattuple;

DROP TABLE IF EXISTS bloat_orders;
CREATE TABLE bloat_orders (
    id INT PRIMARY KEY,
    seq INT NOT NULL,
    note TEXT NOT NULL
) WITH (autovacuum_enabled = false, fillfactor = 100);

INSERT INTO bloat_orders SELECT g, 0, repeat('b', 180) FROM generate_series(1, 5000) g;
CREATE INDEX idx_bloat_seq ON bloat_orders (seq);

-- Baseline measurement
SELECT pg_relation_size('bloat_orders') AS heap_bytes,
       pg_indexes_size('bloat_orders') AS idx_bytes,
       age(relfrozenxid) AS xid_age
FROM pg_class WHERE relname = 'bloat_orders';
SELECT table_len, tuple_count, dead_tuple_count, free_space FROM pgstattuple('bloat_orders');

-- Induce 10x bloat via non-HOT updates updating indexed column `seq`
DO $$
BEGIN
    FOR i IN 1..10 LOOP
        UPDATE bloat_orders SET seq = seq + 1;
    END LOOP;
END $$;

SELECT table_len, tuple_count, dead_tuple_count, dead_tuple_len, free_space FROM pgstattuple('bloat_orders');

-- Plain VACUUM marks dead space reusable in FSM without shrinking OS file size!
VACUUM bloat_orders;
SELECT table_len, tuple_count, dead_tuple_count, free_space FROM pgstattuple('bloat_orders');

-- VACUUM FULL rewrites heap + index cleanly back to OS (takes ACCESS EXCLUSIVE lock)
VACUUM FULL bloat_orders;
SELECT table_len, tuple_count, dead_tuple_count, free_space FROM pgstattuple('bloat_orders');
