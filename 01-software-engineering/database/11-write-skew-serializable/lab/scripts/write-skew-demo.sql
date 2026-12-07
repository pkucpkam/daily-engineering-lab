-- DB-11 · Thực hành tay: mở 2 cửa sổ psql
--   docker compose up -d
--   docker exec -it db-11-postgres psql -U lab -d ssi_lab      (cửa sổ A và B)
-- Chạy TỪNG DÒNG theo thứ tự đánh số, xen kẽ A/B.

-- =============== Phần 1: REPEATABLE READ → write skew ===============
-- reset: UPDATE on_call SET on_duty = true;
-- A1: BEGIN ISOLATION LEVEL REPEATABLE READ;
-- B1: BEGIN ISOLATION LEVEL REPEATABLE READ;
-- A2: SELECT count(*) FROM on_call WHERE shift_id = 1 AND on_duty;   -- 2
-- B2: SELECT count(*) FROM on_call WHERE shift_id = 1 AND on_duty;   -- 2
-- A3: UPDATE on_call SET on_duty = false WHERE shift_id = 1 AND doctor = 'alice';
-- B3: UPDATE on_call SET on_duty = false WHERE shift_id = 1 AND doctor = 'bob';
-- A4: COMMIT;
-- B4: COMMIT;                                                        -- thành công!
-- A5: SELECT count(*) FROM on_call WHERE shift_id = 1 AND on_duty;   -- 0  ← invariant bị phá

-- =============== Phần 2: SERIALIZABLE → 40001 ===============
-- reset: UPDATE on_call SET on_duty = true;
-- Lặp lại Phần 1 nhưng thay bằng: BEGIN ISOLATION LEVEL SERIALIZABLE;
-- Trước A4, ở cửa sổ thứ 3 xem dấu vết đọc:
SELECT pid, locktype, relation::regclass, page, tuple, mode
FROM pg_locks
WHERE mode = 'SIReadLock'
ORDER BY pid, locktype;
-- B4 (hoặc B3) sẽ nhận:
--   ERROR:  could not serialize access due to read/write dependencies among transactions
--   DETAIL: Reason code: Canceled on identification as a pivot, during commit attempt.
--   HINT:   The transaction might succeed if retried.

-- =============== Phần 3: false positive do Seq Scan ===============
-- reset: UPDATE on_call SET on_duty = true;
-- A: SERIALIZABLE, đọc + sửa shift 1;  B: SERIALIZABLE, đọc + sửa shift 2000
-- Không có index → Seq Scan → SIRead lock cấp RELATION → B vẫn bị 40001 dù không đụng ca của A.
-- Sau đó: CREATE INDEX on_call_shift_idx ON on_call (shift_id); ANALYZE on_call;
-- Lặp lại → cả hai COMMIT được; pg_locks chỉ còn khóa 'page' (index) + 'tuple' (heap).

-- =============== Phần 4: sửa bằng FOR UPDATE (READ COMMITTED) ===============
-- reset: UPDATE on_call SET on_duty = true;
-- A1: BEGIN;  SELECT * FROM on_call WHERE shift_id = 1 ORDER BY id FOR UPDATE;
-- B1: BEGIN;  SELECT * FROM on_call WHERE shift_id = 1 ORDER BY id FOR UPDATE;   -- treo, chờ A
-- A2: UPDATE on_call SET on_duty = false WHERE shift_id = 1 AND doctor = 'alice'; COMMIT;
-- B : được nhả, thấy alice on_duty = false → chỉ còn 1 người → KHÔNG xin nghỉ; ROLLBACK;
