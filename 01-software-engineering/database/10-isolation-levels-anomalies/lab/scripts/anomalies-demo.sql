DROP TABLE IF EXISTS iso_contracts;
CREATE TABLE iso_contracts (
    id INT PRIMARY KEY,
    status TEXT NOT NULL,
    amount INT NOT NULL,
    version INT NOT NULL DEFAULT 1
);

INSERT INTO iso_contracts VALUES
(1, 'PENDING', 1000, 1),
(2, 'PENDING', 1000, 1),
(3, 'PENDING', 1000, 1),
(4, 'APPROVED', 500, 1);

-- Reproduce interactively with 2 psql sessions:
-- Session A: BEGIN ISOLATION LEVEL READ COMMITTED;
--   SELECT amount FROM iso_contracts WHERE id = 1; -- sees 1000
--   SELECT COUNT(*) FROM iso_contracts WHERE status = 'PENDING'; -- sees 3
-- Session B:
--   UPDATE iso_contracts SET amount = 2000 WHERE id = 1;
--   INSERT INTO iso_contracts VALUES (5, 'PENDING', 1000, 1);
--   COMMIT;
-- Session A:
--   Re-run SELECT amount & COUNT(*) -> 2000 (Non-repeatable read!) & 4 (Phantom read!)
-- Repeat Session A with BEGIN ISOLATION LEVEL REPEATABLE READ -> PG Snapshot Isolation prevents BOTH!
