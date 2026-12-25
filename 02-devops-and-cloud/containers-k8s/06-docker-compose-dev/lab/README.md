# CTR-06 · Lab — Môi trường dev một lệnh

> **Mục tiêu:** từ máy sạch tới request đầu tiên thành công bằng một lệnh, lặp lại được.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần Docker Compose v2 và khoảng 3 GB RAM trống.

## 1. Bắt đầu từ bản hỏng
Lấy compose ở README §4.1, bỏ hết `healthcheck` và đổi `depends_on` thành dạng ngắn. `docker compose down -v && docker compose up -d`, đọc log API. Ghi lại lỗi đầu tiên. (App có thể vẫn lên nếu nó tự thử lại; khi đó đo xem mất bao lâu.)

## 2. Sửa từng phần
Thêm healthcheck cho từng service, quan sát `docker compose ps` chuyển `starting` → `healthy`. Dùng `docker inspect … .State.Health` để xem kết quả từng lần kiểm tra.

## 3. Đo
| Lần | `down -v` rồi `up -d --wait` (s) | Request đầu tiên thành công? |
| ---: | ---: | :---: |
| 1 | | |
| 2 | | |
| 3 | | |
| 4 | | |
| 5 | | |

Service nào quyết định tổng thời gian? (Gợi ý: `docker compose events` hoặc cột CREATED/STATUS.)

## 4. Thử phá
1. `docker compose restart postgres` khi đang có tải: `while true; do curl -s -o /dev/null -w '%{http_code} %{time_total}\n' localhost:8080/products/1; sleep 0.2; done`.
2. Sửa script init, `up -d`: có tác dụng không?
3. Gửi message Kafka từ host (`localhost:9092`) và từ container (`kafka:19092`).

## 5. Dọn dẹp
`docker compose down -v` — xóa cả dữ liệu lab. Kiểm tra lại tên dự án trước khi gõ.

## 6. Khi gặp lỗi
- `port is already allocated`: đang có PostgreSQL trên máy → `DB_PORT=55432 docker compose up -d`.
- Kafka không healthy: chạy tay lệnh trong healthcheck bằng `docker compose exec kafka sh -c '…'` để thấy lỗi thật.
- `database files are incompatible with server`: volume từ phiên bản PostgreSQL khác.
