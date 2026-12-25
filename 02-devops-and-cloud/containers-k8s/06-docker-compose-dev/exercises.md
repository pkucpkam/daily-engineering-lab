# CTR-06 · Bài tập — Docker Compose cho dev

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đợi tới khi nào?
Với mỗi khai báo, `api` khởi động lúc nào và có chắc truy vấn được DB không: (a) không có `depends_on`; (b) `depends_on: [db]`; (c) `service_healthy` với healthcheck `["CMD","true"]`; (d) `service_healthy` với `pg_isready -h 127.0.0.1`; (e) `service_completed_successfully` trên service `migrate`.

### E2. Còn hay mất?
Bảng `orders` có 100 dòng trong named volume. Sau mỗi lệnh còn bao nhiêu: `stop` + `start`; `down` + `up`; `down -v` + `up`; đổi tên thư mục dự án + `up` (không có `name:`); sửa `init.sql` + `up`; `docker volume prune` khi dự án đang `down`?

### E3. Biến đi đâu?
`.env` chứa `DB_PORT=5555` và `FEATURE_X=on`. Compose có `ports: ["${DB_PORT}:5432"]`, không có `env_file`. Trong container api, `$DB_PORT`, `$FEATURE_X` có giá trị không? Muốn có thì làm gì?

### E4. Kafka từ hai phía
Chỉ có một listener quảng bá `localhost:9092`. Consumer ở IDE và consumer trong container: ai chạy, ai lỗi, lỗi hiện lúc nào (bootstrap hay sau đó)?

## 🟡 L2 — Apply
### E5. Môi trường một lệnh
Làm [lab/](./lab/README.md): API + PostgreSQL + Redis + Kafka, `docker compose up -d --wait`.
- [ ] 5 lần liên tiếp từ trạng thái `down -v` đều gọi API thành công ngay khi lệnh kết thúc.
- [ ] Ghi thời gian từng lần.

### E6. Ba kịch bản reset
Viết Makefile/script với `up`, `reset-db` (chỉ xóa dữ liệu DB), `reset-all`, `snapshot`, `restore`. `reset-*` phải hỏi xác nhận.
- [ ] `restore` đưa DB về đúng trạng thái đã `snapshot`, dùng `pg_dump`.

### E7. Chịu lỗi giữa chừng
Đang chạy ổn, `docker compose restart postgres`. API phản ứng thế nào trong 30 giây? Sửa để nó tự hồi phục và request lỗi thất bại *nhanh*.
- [ ] Ghi lại số request lỗi và thời gian mỗi lỗi, trước và sau khi chỉnh Hikari.

## 🔴 L3 — Deep
### E8. "Máy ai cũng chạy, trừ máy mới"
```text
Người mới clone repo, docker compose up:
postgres-1  | database system is ready to accept connections   (10:00:04)
migrate-1   | FATAL: password authentication failed for user "shop"  (10:00:03) → exit 1
api-1       | relation "orders" does not exist (10:00:09)
Máy cũ: chạy bình thường. compose: migrate depends_on [postgres]; api depends_on [migrate, postgres]
postgres healthcheck: pg_isready -U shop
init: 01-create-user.sql tạo user shop; POSTGRES_USER mặc định
```
1. Dựng lại dòng thời gian, giải thích từng lỗi. 2. Vì sao máy cũ không bao giờ thấy? 3. Healthcheck sai ở đâu? 4. Vì sao API vẫn khởi động dù migrate hỏng? 5. Viết compose đúng.
- [ ] Nêu cách CI phát hiện loại lỗi này.

## 🏆 Challenge
Thêm profile `observability` (Prometheus + Grafana, dashboard nạp sẵn từ file) và profile `load` (k6 chạy một kịch bản).

---
➡️ Đáp án: [solutions.md](./solutions.md)
