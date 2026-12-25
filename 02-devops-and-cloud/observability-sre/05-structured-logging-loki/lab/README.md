# OBS-05 · Lab — Logback JSON, Loki, tìm theo trace id

> **Mục tiêu:** một `requestId`, log của ba service. **Thời lượng:** 75 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**

## 1. Ba service
Một Spring Boot 3.4+ chạy ba bản với tên khác nhau (`gateway` → `orders` → `inventory`), gọi nhau bằng `RestClient`. `CorrelationFilter` ở [README §4.2](../README.md). Interceptor của client *chuyển tiếp* header:
```java
ClientHttpRequestInterceptor forwardRequestId = (request, body, execution) -> {
    String requestId = MDC.get("requestId");
    if (requestId != null) request.getHeaders().set("X-Request-Id", requestId);
    return execution.execute(request, body);
};
```
`logging.structured.format.console: ecs`. Ghi ra `logs/<tên>.json`.

## 2. Loki + Alloy + Grafana
```yaml
# compose.yaml
services:
  loki: { image: "grafana/loki:3.3.2", ports: ["3100:3100"] }
  alloy:
    image: grafana/alloy:v1.5.1
    command: ["run", "/etc/alloy/config.alloy"]
    volumes: ["./config.alloy:/etc/alloy/config.alloy", "./logs:/logs"]
  grafana: { image: "grafana/grafana:11.4.0", ports: ["3000:3000"] }
```
```text
// config.alloy
local.file_match "apps" { path_targets = [{ __path__ = "/logs/*.json", env = "lab" }] }
loki.source.file "apps" { targets = local.file_match.apps.targets
  forward_to = [loki.process.apps.receiver] }
loki.process "apps" {
  stage.json   { expressions = { app = "service.name", level = "log.level" } }
  stage.labels { values = { app = "", level = "" } }
  forward_to = [loki.write.default.receiver]
}
loki.write "default" { endpoint { url = "http://loki:3100/loki/api/v1/push" } }
```
Khóa có dấu chấm trong ECS cần cú pháp JMESPath có ngoặc kép (`"\"service.name\""`) nếu nó không lồng; xem một dòng log thật trước.

## 3. Truy vấn
Gửi 500 request, 2% lỗi ở `inventory`. **Dự đoán** câu nào chậm nhất.

| # | Câu hỏi | LogQL | Kết quả |
| :---: | :--- | :--- | :--- |
| 1 | mọi log của một `requestId` | | |
| 2 | request > 500 ms ở orders | | |
| 3 | số lỗi mỗi phút theo app | | |
| 4 | requestId của 5 lỗi gần nhất | | |

## 4. Phá
- Xóa `try-with-resources` của MDC, tắt đặt ID mới khi thiếu header. Tìm một dòng mang ID sai.
- Gọi `inventory` trong `CompletableFuture`. ID còn không?
- Đưa `requestId` thành nhãn. Xem số stream: `curl -sG localhost:3100/loki/api/v1/series --data-urlencode 'match[]={env="lab"}' | jq '.data | length'`.

## Kỳ vọng
Số stream từ khoảng 6 nhảy lên hàng trăm.

## 🧹 Teardown
`docker compose down -v`

## Khi gặp lỗi
- Không thấy log: `localhost:12345` là giao diện của Alloy; xem thành phần nào đỏ.
- `entry too far behind`: log có dấu thời gian cũ.
