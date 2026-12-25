# OBS-11 · Lab — Game day: giết pod, DB chậm, đứt phụ thuộc

> **Mục tiêu:** ba thí nghiệm, đúng phương pháp. **Thời lượng:** 120 phút · **Cấp:** L3
> ⚠️ **Chưa chạy kiểm chứng.** Chỉ trên máy mình hoặc môi trường thử.

## 1. Môi trường
App `orders` + PostgreSQL + `inventory`, qua Toxiproxy (Docker Compose là đủ; phần giết pod cần kind với 3 bản).
```yaml
# compose.yaml
services:
  toxiproxy: { image: "ghcr.io/shopify/toxiproxy:2.9.0", ports: ["8474:8474", "15432:15432", "18080:18080"] }
  db: { image: "postgres:16", environment: { POSTGRES_PASSWORD: lab } }
  inventory: { image: "hashicorp/http-echo:1.0", command: ["-text={\"stock\":5}", "-listen=:8080"] }
```
```bash
curl -s -X POST localhost:8474/proxies -d '{"name":"db","listen":"0.0.0.0:15432","upstream":"db:5432"}'
curl -s -X POST localhost:8474/proxies -d '{"name":"inventory","listen":"0.0.0.0:18080","upstream":"inventory:8080"}'
```
App nối tới `localhost:15432` và `localhost:18080`. Tải đều 50 rps suốt buổi.

## 2. Steady state
5 phút không tiêm gì: thành công ____%, p99 ____ ms.

**Thử nút dừng trước:** thêm toxic, xóa toxic, xác nhận p99 về bình thường.
```bash
curl -s -X POST localhost:8474/proxies/db/toxics -d '{"name":"slow","type":"latency","attributes":{"latency":2000}}'
curl -s -X DELETE localhost:8474/proxies/db/toxics/slow
```

## 3. Ba phiếu
| | A. Giết 1 pod | B. DB chậm +2 s, 3 phút | C. inventory đứt 2 phút |
| :--- | :--- | :--- | :--- |
| Giả thuyết (có số) | | | |
| Điều kiện dừng | | | |
| Thành công thấp nhất | | | |
| p99 cao nhất | | | |
| Cảnh báo có kêu? | | | |
| Hồi phục sau khi gỡ | | | |
| Đúng/sai | | | |

C: đổi `enabled` của proxy: `curl -X POST localhost:8474/proxies/inventory -d '{"enabled":false}'`.

## 4. Sửa một thứ, chạy lại
Chọn giả thuyết sai đáng sửa nhất. Sửa (timeout, breaker, preStop…). Chạy lại *đúng* thí nghiệm đó.

| | Trước | Sau |
| :--- | ---: | ---: |
| Thành công thấp nhất | | |
| Hồi phục | | |

## Kỳ vọng
B ảnh hưởng *cả endpoint không dùng DB* nếu chung thread pool: đó là phát hiện hay nhất của buổi này.

## 🧹 Teardown
`docker compose down -v`

## Khi gặp lỗi
- p99 không đổi khi tiêm: app đang nối thẳng, không qua Toxiproxy.
