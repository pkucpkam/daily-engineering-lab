-- DB-13 · Truy vết blocking tree — chạy khi "mọi thứ treo"
-- Gốc = phiên đang chặn người khác nhưng bản thân không bị ai chặn.
WITH RECURSIVE edges AS (
    SELECT a.pid, b.blocker
    FROM pg_stat_activity a
    CROSS JOIN LATERAL unnest(pg_blocking_pids(a.pid)) AS b(blocker)
),
tree AS (
    SELECT e.blocker AS root, e.pid, 1 AS depth
    FROM edges e
    WHERE e.blocker NOT IN (SELECT pid FROM edges)
    UNION
    SELECT t.root, e.pid, t.depth + 1
    FROM tree t JOIN edges e ON e.blocker = t.pid
)
SELECT t.root,
       count(DISTINCT t.pid)   AS blocked_total,
       max(t.depth)            AS max_depth,
       r.usename, r.application_name, r.client_addr,
       r.state,
       now() - r.xact_start    AS xact_age,
       now() - r.state_change  AS in_state_for,
       left(r.query, 100)      AS last_query
FROM tree t JOIN pg_stat_activity r ON r.pid = t.root
GROUP BY t.root, r.usename, r.application_name, r.client_addr, r.state, r.xact_start, r.state_change, r.query
ORDER BY blocked_total DESC;

-- Chi tiết từng cạnh: ai chờ khóa gì
SELECT a.pid, a.wait_event_type, a.wait_event, pg_blocking_pids(a.pid) AS blocked_by,
       l.locktype, l.mode, l.relation::regclass, now() - a.query_start AS waiting_for,
       left(a.query, 60) AS query
FROM pg_stat_activity a
LEFT JOIN pg_locks l ON l.pid = a.pid AND NOT l.granted
WHERE cardinality(pg_blocking_pids(a.pid)) > 0
ORDER BY a.query_start;

-- Xử lý gốc (sau khi đã xác nhận!):
--   SELECT pg_cancel_backend(<pid>);     -- hủy câu lệnh đang chạy (phiên 'active')
--   SELECT pg_terminate_backend(<pid>);  -- đóng cả phiên (bắt buộc với 'idle in transaction')
