CREATE EXTENSION IF NOT EXISTS pageinspect;

DROP TABLE IF EXISTS mvcc_accounts;
CREATE TABLE mvcc_accounts (
    id INT PRIMARY KEY,
    owner TEXT NOT NULL,
    balance INT NOT NULL
);

INSERT INTO mvcc_accounts VALUES (1, 'Alice', 1000);

-- Inspect initial tuple xmin/xmax
SELECT lp, t_xmin, t_xmax, t_ctid, to_hex(t_infomask) AS infomask
FROM heap_page_items(get_raw_page('mvcc_accounts', 0));

-- Run UPDATE in another psql session (without COMMIT) to observe:
-- 1) Concurrent SELECT sees 1000 (snapshot before Xmin, non-blocking)
-- 2) heap_page_items shows lp=1 (t_xmax=X2, t_ctid=(0,2)) AND lp=2 (t_xmin=X2, t_xmax=0)
-- 3) REPEATABLE READ holds snapshot taken at first query; READ COMMITTED takes fresh snapshot per statement!
