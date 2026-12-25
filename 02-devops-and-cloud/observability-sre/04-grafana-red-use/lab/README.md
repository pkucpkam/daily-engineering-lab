# OBS-04 · Lab — Dashboard RED nằm trong git

> **Mục tiêu:** sáu ô, nạp tự động, qua phép thử 30 giây. **Thời lượng:** 75 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Dùng app và Prometheus của [OBS-02](../../02-prometheus-promql/lab/README.md).

## 1. Giấy trước
Vẽ sáu ô, mỗi ô: câu hỏi / truy vấn / "nếu xấu thì tôi ___".

## 2. Grafana có provisioning
```text
grafana/
├── provisioning/datasources/prom.yaml
├── provisioning/dashboards/files.yaml
└── dashboards/red.json
```
```bash
docker run -d --name graf -p 3000:3000 --add-host=host.docker.internal:host-gateway \
  -v "$PWD/grafana/provisioning:/etc/grafana/provisioning" \
  -v "$PWD/grafana/dashboards:/var/lib/grafana/dashboards" grafana/grafana:11.4.0
```
Sửa `url` của datasource thành `http://host.docker.internal:9090`.

Dựng bằng giao diện (đăng nhập admin/admin, chỉ trên máy mình), xuất JSON, lưu vào `dashboards/red.json`, đặt `uid` và biến `service` (`label_values(http_server_requests_seconds_count, application)`).

Kiểm: `docker rm -f graf`, chạy lại. Còn nguyên?

## 3. Sự cố giả
Nhờ người khác (hoặc viết script ngẫu nhiên) chọn một trong bốn và bật:
1. `/flaky` lỗi 40%.
2. `/slow` thêm 2 giây.
3. Giữ kết nối DB 3 giây trong giao dịch (pool 5).
4. Dừng một bản.

| Lần | Thời gian tới câu trả lời đúng | Nhìn ô nào | Ô nào thừa |
| :---: | ---: | :--- | :--- |
| 1 | | | |
| 2 | | | |
| 3 | | | |

## 4. Mốc deploy
Gọi API annotation ngay khi bật lỗi. Lần sau có nhanh hơn không?

## 5. Bỏ
Xóa một ô không ai nhìn trong ba lần trên. Khó hơn thêm ô.

## Kỳ vọng
Sự cố 3 khó nhất nếu thiếu ô pending.

## 🧹 Teardown
`docker rm -f graf prom`

## Khi gặp lỗi
- `Datasource not found`: `uid` trong JSON khác `prom`.
- Biến rỗng: chưa có metric trong khoảng thời gian đang xem.
