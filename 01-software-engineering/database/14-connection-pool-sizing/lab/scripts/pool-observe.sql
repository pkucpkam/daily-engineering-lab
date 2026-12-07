-- DB-14 · Nhìn pool từ phía DB

-- 1. Bao nhiêu connection, từ đâu, đang làm gì
SELECT application_name, client_addr, state, count(*)
FROM pg_stat_activity
WHERE backend_type = 'client backend'
GROUP BY 1, 2, 3 ORDER BY 4 DESC;

-- 2. Còn bao nhiêu slot
SELECT current_setting('max_connections')::int                       AS max_conn,
       current_setting('superuser_reserved_connections')::int        AS reserved,
       (SELECT count(*) FROM pg_stat_activity)                        AS used;

-- 3. Dấu hiệu "pool cạn nhưng DB rảnh": nhiều phiên idle in transaction hoặc active rất lâu
SELECT pid, application_name, state, now() - xact_start AS xact_age, now() - state_change AS in_state,
       wait_event_type, wait_event, left(query, 60) AS query
FROM pg_stat_activity
WHERE backend_type = 'client backend' AND state <> 'idle'
ORDER BY xact_start;

-- 4. Bộ nhớ: mỗi backend có phần riêng; work_mem có thể được cấp NHIỀU lần trong 1 query
SHOW work_mem;
SHOW shared_buffers;

-- PgBouncer console (psql -h localhost -p 6432 -U lab pgbouncer):
--   SHOW POOLS;    -- cl_active, cl_waiting, sv_active, sv_idle, maxwait
--   SHOW STATS;
