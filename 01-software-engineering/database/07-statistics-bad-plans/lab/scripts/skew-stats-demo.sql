DROP TABLE IF EXISTS skewed_events;
CREATE TABLE skewed_events (
    id BIGINT PRIMARY KEY,
    country TEXT NOT NULL,
    city TEXT NOT NULL,
    tenant_id INT NOT NULL,
    payload TEXT NOT NULL
);
ALTER TABLE skewed_events SET (autovacuum_enabled = false);

-- Initial small seed analyzed so planner caches tiny estimates
INSERT INTO skewed_events
SELECT g, 'US', 'NYC', (g % 20) + 1, repeat('x', 80)
FROM generate_series(1, 200) g;
CREATE INDEX idx_skew_tenant ON skewed_events (tenant_id);
CREATE INDEX idx_skew_country_city ON skewed_events (country, city);
ANALYZE skewed_events;

-- Sudden bulk skewed load WITHOUT running ANALYZE:
-- 40,000 correlated rows (VN + HCMC) plus whale tenant_id = 1 (45,000 rows) vs normal tenants (10 rows)
INSERT INTO skewed_events
SELECT 200 + g,
       CASE WHEN g <= 40000 THEN 'VN' ELSE 'JP' END,
       CASE WHEN g <= 40000 THEN 'HCMC' ELSE 'TYO' END,
       CASE WHEN g <= 45000 THEN 1 ELSE ((g % 50) + 2) END,
       repeat('x', 80)
FROM generate_series(1, 50000) g;

-- 1) Before ANALYZE: stale pg_stats severely underestimates!
EXPLAIN (ANALYZE, BUFFERS) SELECT id, payload FROM skewed_events WHERE country = 'VN' AND city = 'HCMC';

-- 2) After ANALYZE (single-column MCV) vs CREATE STATISTICS (correlated dependencies + MCV)
ANALYZE skewed_events;
SELECT attname, n_distinct, most_common_vals, most_common_freqs FROM pg_stats WHERE tablename = 'skewed_events';
EXPLAIN (ANALYZE, BUFFERS) SELECT id, payload FROM skewed_events WHERE country = 'VN' AND city = 'HCMC';

CREATE STATISTICS st_country_city (dependencies, mcv) ON country, city FROM skewed_events;
ANALYZE skewed_events;
EXPLAIN (ANALYZE, BUFFERS) SELECT id, payload FROM skewed_events WHERE country = 'VN' AND city = 'HCMC';

-- 3) Generic plan trap on skewed tenant_id
PREPARE q_tenant(INT) AS SELECT id, payload FROM skewed_events WHERE tenant_id = $1;
-- Executes 5 custom plans first; 6th+ evaluates generic plan!
EXECUTE q_tenant(2);
EXECUTE q_tenant(3);
EXECUTE q_tenant(4);
EXECUTE q_tenant(5);
EXECUTE q_tenant(6);
EXPLAIN (ANALYZE) EXECUTE q_tenant(2); -- Observe Index/Bitmap vs Generic plan switch
SELECT name, generic_plans, custom_plans FROM pg_prepared_statements;
