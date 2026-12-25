# OBS-06 · Lab — Trace xuyên 3 service và Kafka

> **Mục tiêu:** gắn agent, làm đứt trace, nối lại. **Thời lượng:** 90 phút · **Cấp:** L3
> ⚠️ **Chưa chạy kiểm chứng.**

## 1. Hạ tầng
```yaml
# compose.yaml
services:
  jaeger: { image: "jaegertracing/all-in-one:1.64.0", ports: ["16686:16686", "4317:4317", "4318:4318"] }
  kafka: { image: "apache/kafka:3.9.0", ports: ["9092:9092"] }
```
Jaeger cho gọn; Tempo + Grafana là bước sau.

## 2. App
Dùng ba service của [OBS-05 lab](../../05-structured-logging-loki/lab/README.md): `gateway → orders → inventory`. `orders` gửi `order.placed` lên Kafka; thêm `notifier` tiêu thụ. Chạy mỗi cái với agent:
```bash
export OTEL_EXPORTER_OTLP_ENDPOINT=http://localhost:4318 OTEL_METRICS_EXPORTER=none OTEL_LOGS_EXPORTER=none
OTEL_SERVICE_NAME=orders java -javaagent:opentelemetry-javaagent.jar -jar app.jar --server.port=8082
```
**Dự đoán** số span trước khi mở Jaeger: ______. Thật: ______

## 3. Đọc
| Câu hỏi | Trả lời |
| :--- | :--- |
| Đường găng gồm những span nào? | |
| Khoảng trống lớn nhất ở đâu? | |
| `notifier` là con hay link? | |
| Log của request có `trace_id` chưa? (`%mdc{trace_id}`) | |

## 4. Làm đứt
| Cách phá | Trace trông thế nào? | Sửa |
| :--- | :--- | :--- |
| `inventory` chạy không agent | | |
| `orders` gọi qua một proxy xóa `traceparent` | | |
| `OTEL_PROPAGATORS=b3` chỉ ở `inventory` | | |
| `orders` = `always_on`, `gateway` = `parentbased_traceidratio` 10% | | |

## 5. N+1 nhìn bằng mắt
Cho `orders` gọi `inventory` một lần mỗi mặt hàng, 10 mặt hàng. Chụp trace. Đổi sang gọi một lần cho cả danh sách. So thời gian.

## 6. Giá của agent
Đo thời gian khởi động và p99 ở 200 rps, có và không có agent.

| | Không | Có |
| :--- | ---: | ---: |
| Khởi động | | |
| p99 | | |

## Kỳ vọng
Service không gắn agent vẫn *có thể* nằm giữa mà trace không đứt, chỉ khi nó chuyển tiếp header; mặc định thì không.

## 🧹 Teardown
`docker compose down -v`

## Khi gặp lỗi
- Không có trace: thêm `-Dotel.javaagent.debug=true`; cổng 4318 là HTTP, 4317 là gRPC.
- `unknown_service:java`: thiếu `OTEL_SERVICE_NAME`.
