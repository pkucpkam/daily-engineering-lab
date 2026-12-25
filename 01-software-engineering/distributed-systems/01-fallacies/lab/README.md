# DIST-01 · Lab — Phá mạng có kiểm soát bằng Toxiproxy

> **Mục tiêu:** tạo đơn hai lần bằng một trả lời bị mất, rồi sửa.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần Docker và JDK 21.

## 1. Dựng
```yaml
# compose.yaml
services:
  toxiproxy:
    image: ghcr.io/shopify/toxiproxy:2.9.0
    ports: ["127.0.0.1:8474:8474", "127.0.0.1:18080:18080"]
    extra_hosts: ["host.docker.internal:host-gateway"]
```
`StockServer.java` (server, chạy trên host, cổng 8080):
```java
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class StockServer {
    static final AtomicInteger stock = new AtomicInteger(100);
    static final Set<String> processed = ConcurrentHashMap.newKeySet();

    public static void main(String[] args) throws Exception {
        boolean deduplicate = args.length > 0 && args[0].equals("dedup");
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/decrease", exchange -> {
            String key = exchange.getRequestHeaders().getFirst("Idempotency-Key");
            boolean repeated = deduplicate && key != null && !processed.add(key);
            int left = repeated ? stock.get() : stock.decrementAndGet();
            System.out.println("key=" + key + (repeated ? " TRÙNG, bỏ qua" : " trừ kho") + " còn " + left);
            byte[] body = ("left=" + left).getBytes();
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        System.out.println("stock-server 8080, dedup=" + deduplicate);
    }
}
```
`OrderClient.java`:
```java
import java.net.URI;
import java.net.http.*;
import java.time.Duration;

public class OrderClient {
    public static void main(String[] args) throws Exception {
        HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(1)).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:18080/decrease"))
                .header("Idempotency-Key", "order-" + args[0])
                .timeout(Duration.ofSeconds(2))
                .POST(HttpRequest.BodyPublishers.noBody()).build();
        for (int attempt = 1; attempt <= 3; attempt++) {
            long start = System.nanoTime();
            try {
                System.out.println("lần " + attempt + ": " + http.send(request, HttpResponse.BodyHandlers.ofString()).body());
                return;
            } catch (Exception e) {
                System.out.printf("lần %d: %s sau %d ms%n", attempt, e.getClass().getSimpleName(), (System.nanoTime() - start) / 1_000_000);
            }
        }
    }
}
```
Tạo proxy:
```bash
curl -s -X POST localhost:8474/proxies -d '{"name":"stock","listen":"0.0.0.0:18080","upstream":"host.docker.internal:8080"}'
```

## 2. Kịch bản
Trước mỗi kịch bản, **viết dự đoán**: client in gì, server in mấy dòng?

| # | Toxic | Lệnh |
| :---: | :--- | :--- |
| 1 | không | — |
| 2 | trễ 500 ms chiều về | `curl -X POST localhost:8474/proxies/stock/toxics -d '{"type":"latency","attributes":{"latency":500}}'` |
| 3 | mất trả lời | `… -d '{"type":"timeout","stream":"downstream","attributes":{"timeout":0}}'` |
| 4 | mất request | `… -d '{"type":"timeout","stream":"upstream","attributes":{"timeout":0}}'` |

Xóa giữa các lần: `curl -X DELETE localhost:8474/proxies/stock/toxics/<tên>` (xem tên bằng `GET /proxies/stock`).

| # | Client thấy | Server in mấy dòng | Kho giảm |
| :---: | :--- | ---: | ---: |
| 1 | | | |
| 2 | | | |
| 3 | | | |
| 4 | | | |

**Kỳ vọng:** 3 và 4 trông *giống hệt nhau* ở client, nhưng kho giảm 3 và 0. Đó là toàn bộ bài học.

## 3. Sửa
Chạy `java StockServer.java dedup`, lặp lại kịch bản 3. Rồi trả lời: server restart giữa chừng thì `processed` còn không? Phải để ở đâu?

## 4. Dọn dẹp
`docker compose down`

## 5. Khi gặp lỗi
- Toxiproxy không nối được host: tường lửa Windows chặn Java; cho phép, hoặc chạy server trong container cùng network.
- JDK `HttpClient` có thể tự gửi lại một số request khi kết nối bị đóng; so số dòng server in với số lần thử để phát hiện.
