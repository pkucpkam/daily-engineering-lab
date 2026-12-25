# CICD-07 · Lab — Canary bằng Nginx, không cần Kubernetes

> **Mục tiêu:** tự chia traffic, tự đo theo phiên bản, dừng bản lỗi sớm.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**

## 1. Hai phiên bản
`Server.java`:
```java
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;

public class Server {
    public static void main(String[] args) throws Exception {
        String version = System.getenv("VERSION");
        double errorRate = Double.parseDouble(System.getenv().getOrDefault("ERROR_RATE", "0"));
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            boolean fail = ThreadLocalRandom.current().nextDouble() < errorRate;
            byte[] body = (version + "\n").getBytes();
            exchange.getResponseHeaders().add("X-Version", version);
            exchange.sendResponseHeaders(fail ? 500 : 200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }
}
```
`docker-compose.yml`:
```yaml
services:
  stable:
    image: eclipse-temurin:21-jdk
    command: java /app/Server.java
    environment: { VERSION: v1, ERROR_RATE: "0.005" }
    volumes: ["./Server.java:/app/Server.java:ro"]
  canary:
    image: eclipse-temurin:21-jdk
    command: java /app/Server.java
    environment: { VERSION: v2, ERROR_RATE: "0.20" }
    volumes: ["./Server.java:/app/Server.java:ro"]
  proxy:
    image: nginx:1.27
    ports: ["8080:80"]
    volumes: ["./nginx.conf:/etc/nginx/conf.d/default.conf:ro"]
```
`nginx.conf`:
```nginx
split_clients "${remote_addr}${request_id}" $pool {
    10%  canary:8080;
    *    stable:8080;
}
server {
    listen 80;
    resolver 127.0.0.11;
    location / { proxy_pass http://$pool; }
}
```

## 2. Đo
```bash
docker compose up -d && sleep 5
for i in $(seq 2000); do curl -s -o /dev/null -w '%{http_code} %header{x-version}\n' localhost:8080/; done > out.txt
sort out.txt | uniq -c
```
(`%header{…}` cần curl ≥ 7.84. 2.000 lần curl tuần tự có thể mất một hai phút; có `hey` hoặc `k6` thì dùng.)

**Dự đoán:** tỉ lệ lỗi tổng? tỉ lệ lỗi của v2?

| | Request | Lỗi | Tỉ lệ |
| :--- | ---: | ---: | ---: |
| v1 | | | |
| v2 | | | |
| tổng | | | |

Nếu cảnh báo của bạn đặt ở "lỗi tổng > 5%", nó có kêu không?

## 3. Quyết định
Viết ngưỡng *trước*, rồi viết `check.sh` đọc `out.txt`, thoát mã 1 khi v2 tệ hơn v1 quá 1 điểm, mã 2 khi v2 có dưới 100 request. Đưa canary về 0%: sửa `10%` thành `0%`… và phát hiện Nginx không nhận `0%`; xóa dòng đó, `docker compose exec proxy nginx -s reload`.

Đo thời gian từ lúc quyết định tới lúc không còn request nào vào v2: ______

## 4. Theo người dùng
Đổi khóa thành `$cookie_uid`. Gửi 50 request cùng cookie: có đổi phiên bản không?

## 5. Blue-green
Thay `split_clients` bằng `upstream` một đích, đổi giữa blue và green bằng reload. Làm E7.

## Kỳ vọng
Lỗi tổng khoảng 2–3% dù v2 lỗi 20%.

## 🧹 Dọn
`docker compose down`

## Khi gặp lỗi
- 502 lúc đầu: container Java đang biên dịch file nguồn, chờ vài giây.
- `host not found in upstream`: thiếu `resolver` khi `proxy_pass` dùng biến.
- Sửa `nginx.conf` không ăn trên Windows: trình soạn thảo thay inode của file mount; `docker compose restart proxy`.
