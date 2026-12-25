# OBS-03 · Lab — Làm nổ Prometheus có kiểm soát

> **Mục tiêu:** đo giá của một chuỗi; tập tìm thủ phạm. **Thời lượng:** 60 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Giới hạn RAM container để không ảnh hưởng máy.

## 1. Máy sinh metric
```java
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public class SeriesGenerator {
    static volatile int users = 100;

    public static void main(String[] args) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(9200), 0);
        server.createContext("/users", exchange -> {
            users = Integer.parseInt(exchange.getRequestURI().getQuery());
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.createContext("/metrics", exchange -> {
            StringBuilder body = new StringBuilder();
            for (int user = 0; user < users; user++) {
                for (int status : new int[] {200, 404, 500}) {
                    body.append("lab_requests_total{user=\"u").append(user).append("\",status=\"").append(status)
                            .append("\"} ").append(System.currentTimeMillis() / 1000 % 100_000).append('\n');
                }
            }
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/plain; version=0.0.4");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }
}
```
Prometheus scrape cổng 9200 mỗi 5 giây, chạy với `--memory=2g`, và tự scrape chính nó.

## 2. Đo
`curl "localhost:9200/users?1000"`, chờ 2 phút mỗi mức. **Dự đoán** cột RAM trước.

| users | chuỗi | `prometheus_tsdb_head_series` | `process_resident_memory_bytes` | `scrape_duration_seconds` | cỡ `/metrics` |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 100 | 300 | | | | |
| 10.000 | 30.000 | | | | |
| 50.000 | 150.000 | | | | |
| 150.000 | 450.000 | | | | |

KB mỗi chuỗi = hiệu RAM ÷ hiệu chuỗi = ______

## 3. Không giảm
Đặt lại 100. RAM và `head_series` sau 1, 5, 30 phút?

## 4. Tìm thủ phạm
Giả vờ chưa biết. Dùng `/tsdb-status`: bấm giờ tới khi nói được tên metric *và* nhãn.

## 5. Ba cách chặn
Với 50.000 user, thử lần lượt và đọc log Prometheus: (a) `sample_limit: 10000`; (b) `labeldrop: user`; (c) `drop` metric.

| Cách | `up` | chuỗi | số liệu còn đúng? |
| :--- | :---: | ---: | :--- |
| a | | | |
| b | | | |
| c | | | |

## Kỳ vọng
(a) `up` về 0 cho job đó. (b) có cảnh báo mẫu trùng, số còn lại là của *một* user ngẫu nhiên.

## 🧹 Teardown
`docker rm -f prom`

## Khi gặp lỗi
- Prometheus bị OOM và khởi động lại mãi: đó chính là sự cố trong §1; xóa thư mục WAL của lab.
