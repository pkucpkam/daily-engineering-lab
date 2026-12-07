CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- 1. BRIN vs B-tree on append-only time-series logs
CREATE TABLE app_logs (id BIGINT, created_at TIMESTAMPTZ, msg TEXT);
INSERT INTO app_logs SELECT g, NOW() + (g * INTERVAL '1 second'), 'msg-' || g FROM generate_series(1, 300000) g;
CREATE INDEX idx_logs_btree ON app_logs USING btree (created_at);
CREATE INDEX idx_logs_brin  ON app_logs USING brin (created_at) WITH (pages_per_range = 32);
SELECT pg_size_pretty(pg_relation_size('idx_logs_btree')) AS btree_size,
       pg_size_pretty(pg_relation_size('idx_logs_brin'))  AS brin_size;

-- 2. Partial + Expression + GIN pg_trgm
CREATE TABLE users_docs (id BIGINT PRIMARY KEY, email TEXT, status TEXT, bio TEXT);
CREATE INDEX idx_users_email_lower ON users_docs (lower(email));
CREATE INDEX idx_users_pending ON users_docs (id) WHERE status = 'PENDING_REVIEW';
CREATE INDEX idx_users_bio_trgm ON users_docs USING gin (bio gin_trgm_ops);
