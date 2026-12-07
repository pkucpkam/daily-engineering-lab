-- DB-12 · Thực hành tay: 3 cửa sổ psql
--   docker compose up -d
--   docker exec -it db-12-postgres psql -U lab -d rowlocks_lab

-- ============ Phần 1: row lock nằm trong tuple, không nằm trong pg_locks ============
-- A: BEGIN; SELECT id FROM jobs FOR UPDATE;            -- khóa 1000 dòng
-- A: SELECT txid_current();                           -- ví dụ 745
-- C: SELECT count(*) FROM pg_locks WHERE pid = <pid của A>;          -- chỉ vài dòng
-- C: SELECT id, xmin, xmax FROM jobs LIMIT 3;                         -- xmax = 745 dù chưa ai xóa
-- A: ROLLBACK;

-- ============ Phần 2: hàng đợi khóa trên 1 dòng ============
-- A: BEGIN; SELECT * FROM orders WHERE id = 10 FOR UPDATE;
-- B: BEGIN; UPDATE orders SET amount = amount + 1 WHERE id = 10;      -- treo
-- C (cửa sổ 3, mở thêm tx thứ ba ở cửa sổ khác nếu muốn): UPDATE orders SET amount = amount + 1 WHERE id = 10;
-- Quan sát từ cửa sổ quan sát:
SELECT pid, state, wait_event_type, wait_event, pg_blocking_pids(pid) AS blocked_by,
       left(query, 60) AS query
FROM pg_stat_activity
WHERE datname = current_database() AND pid <> pg_backend_pid()
ORDER BY backend_start;
-- Kỳ vọng: B chờ 'transactionid' (của A); tx thứ ba chờ 'tuple' (do B đang giữ tuple lock — đứng đầu hàng)

-- ============ Phần 3: NOWAIT / lock_timeout / SKIP LOCKED ============
-- A: BEGIN; SELECT * FROM orders WHERE id = 10 FOR UPDATE;
-- B: SELECT * FROM orders WHERE id = 10 FOR UPDATE NOWAIT;           -- 55P03 ngay
-- B: BEGIN; SET LOCAL lock_timeout = '2s'; SELECT * FROM orders WHERE id = 10 FOR UPDATE;   -- 55P03 sau 2s
-- B: SELECT * FROM orders WHERE id IN (10, 11) FOR UPDATE SKIP LOCKED;                    -- chỉ trả về 11

-- ============ Phần 4: FOR UPDATE + JOIN ============
-- A: BEGIN; SELECT o.id, c.name FROM orders o JOIN customers c ON c.id = o.customer_id WHERE o.id = 10 FOR UPDATE;
-- B: UPDATE customers SET tier = 'VIP' WHERE id = 1;                  -- treo! customer cũng bị khóa
-- A: ROLLBACK;  rồi thử lại với ... FOR UPDATE OF o                   -- B không còn bị chặn
-- A: SELECT * FROM customers c LEFT JOIN orders o ON o.customer_id = c.id FOR UPDATE;
--    → ERROR: FOR UPDATE cannot be applied to the nullable side of an outer join

-- ============ Phần 5: FK và mức khóa của UPDATE ============
-- A: BEGIN; UPDATE customers SET name = 'Binh 2' WHERE id = 2;        -- FOR NO KEY UPDATE
-- B: INSERT INTO orders VALUES (20, 2, 'NEW', 50);                    -- chạy được (FK cần FOR KEY SHARE)
-- A: ROLLBACK; BEGIN; UPDATE customers SET id = 200 WHERE id = 2;     -- đổi PK → FOR UPDATE
-- B: INSERT INTO orders VALUES (21, 2, 'NEW', 50);                    -- treo

-- ============ Phần 6: job queue ============
-- Worker (mỗi cửa sổ là 1 worker):
-- BEGIN;
-- SELECT id FROM jobs WHERE status = 'PENDING' ORDER BY id LIMIT 1 FOR UPDATE SKIP LOCKED;
-- ... xử lý ...
-- UPDATE jobs SET status = 'DONE', processed = processed + 1, worker = 'psql-A' WHERE id = <id>;
-- COMMIT;
