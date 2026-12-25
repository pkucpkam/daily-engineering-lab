# DIST-02 · Lab — Nhìn thấy đọc cũ

> **Mục tiêu:** thấy replica trả lời dữ liệu cũ khi mất liên lạc, và thấy ghi đồng bộ bị treo.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Dùng chung cụm PostgreSQL primary + replica với [DIST-03 lab](../../03-replication-models/lab/README.md); dựng ở đó trước.

## A. Bình thường
```bash
docker compose exec primary psql -U app -c "CREATE TABLE IF NOT EXISTS kv(k text primary key, v int); INSERT INTO kv VALUES('x',0) ON CONFLICT DO NOTHING"
docker compose exec primary psql -U app -c "UPDATE kv SET v = 1 WHERE k='x'"
docker compose exec replica psql -U app -c "SELECT v FROM kv WHERE k='x'"
```

## B. Partition, bất đồng bộ
**Dự đoán:** ghi có thành công không? Đọc replica ra gì? Có lỗi không?
```bash
docker network disconnect dist03_default $(docker compose ps -q replica)
docker compose exec primary psql -U app -c "UPDATE kv SET v = 2 WHERE k='x'"
docker compose exec replica psql -U app -c "SELECT v FROM kv WHERE k='x'"      # exec không cần mạng
docker network connect dist03_default $(docker compose ps -q replica)
```

## C. Partition, đồng bộ
```bash
docker compose exec primary psql -U app -c "ALTER SYSTEM SET synchronous_standby_names = '*'" -c "SELECT pg_reload_conf()"
```
Lặp lại B. `UPDATE` treo. Bấm Ctrl+C, đọc kỹ cảnh báo: dữ liệu đã commit **tại chỗ** chưa? Mở phiên khác và `SELECT` trên primary.

| Kịch bản | Ghi | Đọc replica | Hệ đang chọn |
| :--- | :--- | :--- | :--- |
| A | | | |
| B | | | |
| C | | | |

Trả cấu hình: `ALTER SYSTEM RESET synchronous_standby_names; SELECT pg_reload_conf();`

## D. Câu hỏi
- Ở C, client bị ngắt nhận lỗi, nhưng dữ liệu có trên primary. Đây là kết cục nào trong ba kết cục của [DIST-01](../../01-fallacies/README.md)?
- Nếu ở B có người promote replica thành primary, cái gì sẽ mất?

## Khi gặp lỗi
- Tên network khác: `docker network ls`.
- Nối lại mà replica không bắt kịp: xem log replica; WAL cần thiết có thể đã bị xóa nếu không có replication slot.
