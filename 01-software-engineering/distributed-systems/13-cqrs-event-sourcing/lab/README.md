# DIST-13 · Lab — Projection cho dashboard

> **Mục tiêu:** event store nhỏ trên PostgreSQL, hai projection, dựng lại một projection sai.
> **Thời lượng:** 2 giờ · **Cấp:** L2–L3
> ⚠️ **Chưa chạy kiểm chứng.** Cần PostgreSQL.

## 1. Schema
```sql
CREATE TABLE event (
  position bigint GENERATED ALWAYS AS IDENTITY UNIQUE,
  stream_id text, version int, type text NOT NULL, payload jsonb NOT NULL,
  occurred_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY (stream_id, version));
CREATE TABLE projection_offset (name text PRIMARY KEY, position bigint NOT NULL);
CREATE TABLE daily_summary (day date PRIMARY KEY, deposited bigint NOT NULL DEFAULT 0, withdrawn bigint NOT NULL DEFAULT 0);
```

## 2. Sinh dữ liệu
```sql
INSERT INTO event(stream_id, version, type, payload, occurred_at)
SELECT 'account-' || a, v, CASE WHEN v % 3 = 0 THEN 'Withdrawn' ELSE 'Deposited' END,
       jsonb_build_object('amount', 10 + (a * v) % 90, 'fee', 1), now() - (random() * interval '30 days')
FROM generate_series(1, 2000) a, generate_series(1, 100) v;
```

## 3. Projection bằng một câu SQL có transaction
```sql
BEGIN;
INSERT INTO projection_offset VALUES ('daily', 0) ON CONFLICT DO NOTHING;
SELECT position FROM projection_offset WHERE name = 'daily' FOR UPDATE;     -- :from
WITH batch AS (
  SELECT * FROM event WHERE position > :from ORDER BY position LIMIT 10000
), upsert AS (
  INSERT INTO daily_summary(day, deposited, withdrawn)
  SELECT occurred_at::date,
         coalesce(sum((payload->>'amount')::bigint) FILTER (WHERE type = 'Deposited'), 0),
         coalesce(sum((payload->>'amount')::bigint) FILTER (WHERE type = 'Withdrawn'), 0)
  FROM batch GROUP BY 1
  ON CONFLICT (day) DO UPDATE SET deposited = daily_summary.deposited + excluded.deposited,
                                  withdrawn = daily_summary.withdrawn + excluded.withdrawn
)
UPDATE projection_offset SET position = greatest(position, coalesce((SELECT max(position) FROM batch), 0)) WHERE name = 'daily';
COMMIT;
```
Viết chương trình Java/shell lặp tới khi hết. Trong `psql` dùng `\gset` để lấy `:from`.

## 4. Nhiệm vụ
1. Giết tiến trình giữa chừng nhiều lần. Tổng cuối có đúng không? So với `SELECT sum(...) FROM event`.
2. Lỗi có chủ đích: projection trên quên cộng `fee`. Tạo `daily_summary_v2` có cột `fees`, dựng lại từ 0, đo thời gian, chuyển đọc bằng view.
3. Lệnh rút tiền: nạp stream, `decide`, chèn `version + 1`; chạy 20 luồng cùng một tài khoản.
4. Bẫy thứ tự: mở transaction A chèn sự kiện rồi *chưa commit*; transaction B chèn và commit; chạy projection; commit A. Sự kiện của A có trong tổng không?

| Đo | Dự đoán | Kết quả |
| :--- | ---: | ---: |
| Thời gian xử lý 200.000 sự kiện | | |
| Lệch sau khi giết 5 lần | | |
| Số lần xung đột version với 20 luồng | | |
| Sự kiện bị bỏ sót ở nhiệm vụ 4 | | |

## Khi gặp lỗi
- `daily_summary` gấp đôi: đã chạy lại từ 0 mà không xóa bảng, hoặc commit vị trí ở transaction khác.
- Nhiệm vụ 4 có thể sửa bằng `pg_advisory_xact_lock` khi ghi (tuần tự hóa), hoặc chỉ đọc sự kiện có xid nhỏ hơn `pg_snapshot_xmin(pg_current_snapshot())`.
