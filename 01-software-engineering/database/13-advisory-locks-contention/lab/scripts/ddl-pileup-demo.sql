-- DB-13 · Tái hiện "1 transaction chặn 50 query" bằng 3+ cửa sổ psql
--   docker compose up -d ; docker exec -it db-13-postgres psql -U lab -d locks_lab

-- Cửa sổ A (transaction quên commit):
--   BEGIN; SELECT count(*) FROM accounts;      -- giữ AccessShareLock, rồi để yên
-- Cửa sổ B (migration):
--   ALTER TABLE accounts ADD COLUMN note TEXT; -- treo: cần AccessExclusiveLock
-- Cửa sổ C, D, ... (API đọc):
--   SELECT sum(balance) FROM accounts;          -- treo! xếp hàng sau ALTER
-- Cửa sổ quan sát: chạy scripts/blocking-tree.sql → 1 gốc (A), blocked_total = 1 + số reader
-- Giải phóng: ở A gõ COMMIT (hoặc pg_terminate_backend từ cửa sổ quan sát)

-- Cách đúng cho migration:
--   SET lock_timeout = '2s';
--   ALTER TABLE accounts ADD COLUMN note TEXT;  -- thất bại nhanh (55P03) thay vì kéo sập API; retry sau

-- Advisory lock:
--   A: SELECT pg_advisory_lock(42);  B: SELECT pg_try_advisory_lock(42);   -- f
--   A: BEGIN; SELECT pg_advisory_lock(43); ROLLBACK;  B: SELECT pg_try_advisory_lock(43);   -- f (session lock không nhả khi rollback!)
--   SELECT locktype, classid, objid, objsubid, mode, granted, pid FROM pg_locks WHERE locktype = 'advisory';
