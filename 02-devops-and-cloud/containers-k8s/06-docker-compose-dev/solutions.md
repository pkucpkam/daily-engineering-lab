# CTR-06 · Đáp án — Docker Compose cho dev

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Cùng lúc; may rủi. (b) Sau khi container db khởi động; thường **chưa** truy vấn được. (c) Healthcheck luôn đạt nên như (b): healthcheck giả còn tệ hơn không có. (d) Sau khi DB nhận kết nối TCP: chắc. (e) Sau khi migrate xong với exit 0: schema đã có; DB sẵn sàng nếu migrate tự nó đợi DB.
</details>

### E2
<details><summary>Xem đáp án</summary>

100; 100; 0; "0" (volume mới theo tên dự án mới, dữ liệu cũ vẫn nằm ở volume cũ); 100 và `init.sql` mới **không chạy**; với `docker volume prune` từ Docker 23 chỉ xóa volume vô danh nên còn 100, thêm `-a` thì mất.
</details>

### E3
<details><summary>Xem đáp án</summary>

Không. `.env` chỉ dùng để thay biến trong file compose. Đưa vào container: `environment: { FEATURE_X: "${FEATURE_X}" }` hoặc `env_file: .env`. Ưu tiên cách đầu vì thấy rõ service cần gì.
</details>

### E4
<details><summary>Xem đáp án</summary>

IDE chạy. Container: bootstrap `kafka:9092` **thành công**, nhận về địa chỉ `localhost:9092`, rồi lặp lại cảnh báo `Connection to node 1 (localhost/127.0.0.1:9092) could not be established`. Lỗi sau bootstrap là dấu hiệu đặc trưng của advertised listener sai.
</details>

### E5
<details><summary>Xem đáp án</summary>

Nếu thỉnh thoảng hỏng: `api` chưa có healthcheck nên `--wait` chỉ đợi nó *chạy*. Thêm healthcheck cho API qua `/actuator/health/readiness` (image cần công cụ gọi HTTP; image JRE tối giản có thể dùng một class Java nhỏ).
</details>

### E6
<details><summary>Xem đáp án</summary>

```make
snapshot: ; docker compose exec -T postgres pg_dump -U shop -Fc shop > snapshot.dump
restore:  ; docker compose exec -T postgres pg_restore -U shop -d shop --clean --if-exists < snapshot.dump
reset-db:
	@read -p "Xóa dữ liệu DB? (yes) " a && [ "$$a" = yes ]
	docker compose rm -sf postgres && docker volume rm shop_pgdata && docker compose up -d --wait
```
`-T` cần thiết để không có TTY làm hỏng dữ liệu nhị phân. Trong PowerShell 5, chuyển hướng `>` có thể làm hỏng file nhị phân: dùng `pg_dump -f` trong container rồi `docker compose cp`.
</details>

### E7
<details><summary>Xem đáp án</summary>

Hikari phát hiện connection chết khi mượn ra và thay thế; request trong lúc DB chết chờ tới `connectionTimeout` (mặc định 30 giây) rồi mới lỗi. Đặt 1–2 giây: lỗi nhanh, thread không dồn. Sau khi DB lên, pool tự nối lại, không cần restart app. Nếu app phải restart mới chạy lại, có ai đó đang giữ connection ngoài pool.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Volume trống → PostgreSQL chạy server tạm để init. `migrate` chỉ đợi container *khởi động* nên nối vào khi user `shop` chưa được tạo → password failed → exit 1. DB sẵn sàng thật lúc 10:00:04. API khởi động, không có bảng.
2. Volume của máy cũ đã có user và bảng từ nhiều tháng trước; init không chạy lại.
3. `pg_isready` qua Unix socket trả "đạt" ngay trong giai đoạn init. (`pg_isready` cũng không kiểm tra mật khẩu hay sự tồn tại của user.) Dùng `-h 127.0.0.1`.
4. `depends_on` dạng ngắn không quan tâm exit code.
5.
```yaml
migrate:
  depends_on: { postgres: { condition: service_healthy } }
api:
  depends_on: { migrate: { condition: service_completed_successfully } }
```
và dùng `POSTGRES_USER: shop` thay cho script tạo user.

CI: chạy `docker compose up -d --wait` trên máy sạch rồi gọi một API; đây đúng là điều kiện của "người mới".
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Đã khởi động / healthcheck đạt / đã chạy xong thành công.
2. Compose chỉ lo lúc bắt đầu; DB có thể chết sau đó, production không có Compose.
3. Chỉ `down -v`.
4. Init chỉ chạy khi thư mục dữ liệu trống → reset volume, hoặc chuyển sang công cụ migration.
5. Broker trả địa chỉ quảng bá; host và container cần địa chỉ khác nhau.
</details>
