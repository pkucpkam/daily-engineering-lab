CREATE EXTENSION IF NOT EXISTS pageinspect;

DROP TABLE IF EXISTS events_btree;
CREATE TABLE events_btree (id BIGINT PRIMARY KEY, category INT, region INT, payload TEXT);
INSERT INTO events_btree
SELECT g, CASE WHEN g <= 10 THEN 999 ELSE g % 5 END, g % 100, repeat('a', 80)
FROM generate_series(1, 60000) g;

CREATE INDEX idx_events_category ON events_btree (category);
CREATE INDEX idx_events_region ON events_btree (region);
ANALYZE events_btree;

SELECT root, level, fastroot FROM bt_metap('idx_events_category');
EXPLAIN (ANALYZE, BUFFERS) SELECT id, payload FROM events_btree WHERE category = 999;          -- Index Scan
EXPLAIN (ANALYZE, BUFFERS) SELECT id, payload FROM events_btree WHERE region IN (1, 2, 3, 4); -- Bitmap Heap Scan
EXPLAIN (ANALYZE, BUFFERS) SELECT id, payload FROM events_btree WHERE category = 1;            -- Seq Scan
EXPLAIN (ANALYZE, BUFFERS) SELECT COUNT(*) FROM events_btree WHERE category = 999;            -- Heap Fetches > 0 before VACUUM
VACUUM ANALYZE events_btree;
EXPLAIN (ANALYZE, BUFFERS) SELECT COUNT(*) FROM events_btree WHERE category = 999;            -- Heap Fetches: 0 after VACUUM
