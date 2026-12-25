# CTR-05 · Lab — Compose ba service với ba lỗi mạng

> **Mục tiêu:** luyện quy trình network → DNS → port → địa chỉ nghe, trên lỗi thật.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Bài này *cố ý* có lỗi trong cấu hình; đáp án ở [solutions.md](../solutions.md) E5.

## 1. File
`compose.yaml`:
```yaml
services:
  web:
    image: nginx:1.27-alpine
    volumes: ["./web.conf:/etc/nginx/conf.d/default.conf:ro"]
    ports: ["127.0.0.1:8088:80"]
    networks: [front]
  api:
    image: eclipse-temurin:21
    working_dir: /w
    volumes: ["./Api.java:/w/Api.java:ro"]
    command: ["java", "Api.java"]
    networks: [front]
  cache:
    image: redis:7-alpine
    networks: [back]
networks:
  front:
  back:
```
`web.conf`:
```nginx
server {
  listen 80;
  location / { proxy_pass http://localhost:8080; }
}
```
`Api.java`:
```java
import com.sun.net.httpserver.HttpServer;
import java.net.*;

public class Api {
    public static void main(String[] args) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 8080), 0);
        server.createContext("/", exchange -> {
            String body;
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress("cache", 6379), 1000);
                body = "api ok, cache ok\n";
            } catch (Exception e) {
                body = "api ok, cache lỗi: " + e + "\n";
            }
            byte[] bytes = body.getBytes("UTF-8");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }
}
```

## 2. Nhiệm vụ
`docker compose up -d`, rồi `curl -i localhost:8088`. Sửa cho tới khi thấy `api ok, cache ok`.

Quy tắc: **trước khi sửa, ghi lại bằng chứng**. Không đổi hai thứ cùng lúc.

| # | Triệu chứng | Bước phát hiện | Lệnh & kết quả | Sửa |
| :---: | :--- | :--- | :--- | :--- |
| 1 | | | | |
| 2 | | | | |
| 3 | | | | |

Công cụ: `docker run --rm -it --network container:$(docker compose ps -q api) nicolaka/netshoot`.

## 3. Mở rộng
- Bắt gói: trong netshoot chạy `tcpdump -ni eth0 port 6379`, gọi lại API.
- Tạo lại `cache` (`docker compose up -d --force-recreate cache`), IP có đổi không? API có bị ảnh hưởng không, vì sao?

## 4. Dọn dẹp
`docker compose down`

## 5. Khi gặp lỗi ngoài dự kiến
- nginx không khởi động với `host not found in upstream`: nginx phân giải tên lúc khởi động; service `api` phải tồn tại trên cùng network.
- API chậm lên: `java Api.java` phải biên dịch trước, chờ vài giây.
