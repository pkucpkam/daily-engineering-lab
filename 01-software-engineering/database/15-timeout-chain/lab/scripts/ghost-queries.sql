-- DB-15 · Tìm & xử lý query "ma" (client đã bỏ đi, DB vẫn chạy)

-- 1. Query đang chạy lâu hơn timeout của client (ví dụ 5s)
SELECT pid, application_name, client_addr, state,
       now() - query_start AS running_for, wait_event_type, wait_event, left(query, 80) AS query
FROM pg_stat_activity
WHERE backend_type = 'client backend' AND state = 'active'
  AND now() - query_start > interval '5 seconds'
ORDER BY query_start;

-- 2. Transaction mở rồi bỏ đó (giữ khóa, chặn VACUUM)
SELECT pid, application_name, now() - xact_start AS xact_age, now() - state_change AS idle_for, left(query, 80)
FROM pg_stat_activity
WHERE state IN ('idle in transaction', 'idle in transaction (aborted)')
ORDER BY xact_start;

-- 3. Hủy query (nhẹ — phiên còn sống) / giết phiên (mạnh — rollback transaction)
-- SELECT pg_cancel_backend(<pid>);
-- SELECT pg_terminate_backend(<pid>);

-- 4. Lưới an toàn theo role (áp dụng cho connection MỚI của role)
-- ALTER ROLE order_api SET statement_timeout = '2s';
-- ALTER ROLE order_api SET lock_timeout = '1s';
-- ALTER ROLE order_api SET idle_in_transaction_session_timeout = '10s';
-- ALTER ROLE reporting  SET statement_timeout = '5min';
-- PG 14+: phát hiện client đã ngắt khi query đang chạy (chỉ hỗ trợ trên một số OS, ví dụ Linux)
-- ALTER SYSTEM SET client_connection_check_interval = '2s';

-- 5. Kiểm tra cấu hình hiệu lực của một role
SELECT rolname, unnest(rolconfig) FROM pg_roles WHERE rolconfig IS NOT NULL;
