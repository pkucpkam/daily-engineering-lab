-- Run against Docker PostgreSQL 16 (with pgbench):
-- 1. Initialize pgbench scale 5
--    docker exec -it db-02-postgres pgbench -i -s 5 -U lab wal_lab
-- 2. Measure synchronous_commit = on:
--    docker exec -it db-02-postgres pgbench -c 8 -j 4 -T 10 -U lab wal_lab
-- 3. Measure synchronous_commit = off:
--    docker exec -it db-02-postgres psql -U lab -d wal_lab -c "ALTER SYSTEM SET synchronous_commit = off; SELECT pg_reload_conf();"
--    docker exec -it db-02-postgres pgbench -c 8 -j 4 -T 10 -U lab wal_lab

SHOW wal_level;
SHOW synchronous_commit;
SHOW fsync;
SHOW full_page_writes;
SELECT pg_current_wal_lsn();
CHECKPOINT;
SELECT pg_current_wal_lsn();
