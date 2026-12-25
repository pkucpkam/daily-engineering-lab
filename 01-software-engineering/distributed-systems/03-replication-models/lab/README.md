# DIST-03 · Lab — PostgreSQL primary + replica

> **Mục tiêu:** dựng streaming replication, đo lag trong ba tình huống, promote bằng tay và đếm phần mất.
> **Thời lượng:** 2 giờ · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Lab này còn được [DIST-02](../../02-cap-pacelc/lab/README.md) và [DIST-04](../../04-replication-lag/lab/README.md) dùng lại.

## 1. Dựng
`init/01-replication.sh` (dùng xuống dòng LF, không CRLF):
```bash
#!/bin/bash
set -e
psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -c "CREATE ROLE replicator WITH REPLICATION LOGIN PASSWORD 'repl'"
echo "host replication replicator all scram-sha-256" >> "$PGDATA/pg_hba.conf"
```
`compose.yaml`:
```yaml
name: dist03
services:
  primary:
    image: postgres:16-alpine
    environment: { POSTGRES_USER: app, POSTGRES_PASSWORD: app }
    command: ["postgres", "-c", "wal_level=replica", "-c", "max_wal_senders=5", "-c", "max_slot_wal_keep_size=1GB"]
    volumes: ["./init:/docker-entrypoint-initdb.d:ro", "primary:/var/lib/postgresql/data"]
    ports: ["127.0.0.1:5441:5432"]
    healthcheck: { test: ["CMD-SHELL", "pg_isready -h 127.0.0.1 -U app"], interval: 2s, retries: 30 }
  replica:
    image: postgres:16-alpine
    user: postgres
    environment: { PGPASSWORD: repl }
    depends_on: { primary: { condition: service_healthy } }
    command:
      - bash
      - -c
      - |
        if [ ! -s "$$PGDATA/PG_VERSION" ]; then
          pg_basebackup -h primary -U replicator -D "$$PGDATA" -R -X stream -C -S replica1
          chmod 700 "$$PGDATA"
        fi
        exec postgres
    volumes: ["replica:/var/lib/postgresql/data"]
    ports: ["127.0.0.1:5442:5432"]
volumes: { primary: , replica: }
```
Kiểm tra: `SELECT pg_is_in_recovery();` → primary `f`, replica `t`. `SELECT * FROM pg_stat_replication;` có một dòng `streaming`.

## 2. Tải
```bash
docker compose exec primary pgbench -U app -i -s 20 app
docker compose exec primary pgbench -U app -c 10 -T 60 app
```

## 3. Đo lag
Chạy mỗi giây trên primary: `SELECT pg_wal_lsn_diff(pg_current_wal_lsn(), replay_lsn) bytes, replay_lag FROM pg_stat_replication \watch 1`

| Tình huống | bytes (max) | replay_lag (max) |
| :--- | ---: | ---: |
| rảnh | | |
| pgbench 10 client | | |
| pgbench + trên replica chạy `BEGIN ISOLATION LEVEL REPEATABLE READ; SELECT count(*) FROM pgbench_accounts; SELECT pg_sleep(60);` trong khi primary `VACUUM pgbench_accounts` | | |

Dự đoán tình huống 3 trước: replica chờ hay hủy truy vấn? Sau bao lâu?

## 4. Failover bằng tay
1. Tạo `CREATE TABLE ledger(id bigserial primary key, at timestamptz default now())`.
2. Vòng lặp ghi trên host, ghi lại id *đã báo thành công* cuối cùng.
3. `docker compose pause replica` 2 giây trước, rồi `docker compose kill primary`, `unpause replica`. (Tạo lag một cách có chủ đích.)
4. `docker compose exec replica psql -U app -c "SELECT pg_promote()"`.
5. So `max(id)` với id cuối cùng đã báo thành công. Mất bao nhiêu? Chèn thêm: id mới là bao nhiêu? (Sequence ghi WAL trước 32 giá trị nên có thể nhảy cóc.)

**Không** khởi động lại primary cũ mà chưa dựng nó thành replica. Đó chính là split brain.

## 5. Dọn dẹp
`docker compose down -v`

## 6. Khi gặp lỗi
- Replica khởi động lại liên tục: `docker compose logs replica`. `no pg_hba.conf entry`: script init không chạy (volume cũ, hoặc CRLF).
- `replication slot "replica1" already exists`: lần dựng trước hỏng giữa chừng; `SELECT pg_drop_replication_slot('replica1')`.
- `data directory has invalid permissions`: volume thuộc root; chạy `down -v` rồi thử lại.
