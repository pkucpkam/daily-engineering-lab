---
id: OBS-02
title: "Prometheus: pull model & PromQL"
domain: 02-devops-and-cloud/observability-sre
phase: Y2Q4
kind: lesson
status: draft
prerequisites: [OBS-01]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# OBS-02 · Prometheus: pull model & PromQL

> **TL;DR** — Prometheus *đi hỏi* từng app mỗi 15 giây: "số của anh bây giờ là bao nhiêu?", rồi lưu lại. Mọi thứ còn lại là phép tính trên các mẫu đó.
> - **Counter** chỉ tăng: luôn bọc bằng `rate()`. **Gauge** lên xuống: đọc thẳng. **Histogram**: đếm theo thùng, gộp được giữa các pod.
> - `rate` trước, `sum` sau. Không bao giờ ngược lại.
> - Percentile **không** trung bình được. Cộng thùng rồi mới tính.
> - Cửa sổ `rate` ≥ 4 lần chu kỳ scrape.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | Observability & SRE |
| **Tiên quyết** | [OBS-01](../01-three-pillars/README.md) |

**Phạm vi bắt buộc**
- scrape
- metric types (counter, gauge, histogram, summary)
- rate vs irate
- histogram_quantile
- recording rules
- Micrometer cho Java

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao không tính trung bình của percentile? → §3.5
- Counter reset được xử lý thế nào? → §3.3

**Ý tưởng lab / demo**
- Prometheus scrape Spring Boot Actuator, viết 10 câu PromQL

**Tài liệu gốc gợi ý**
- Site Reliability Engineering & SRE Workbook (sre.google)
- Observability Engineering
- Prometheus docs
- OpenTelemetry docs

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.4 | E1, E2, E3 | tính tay được `rate` từ 4 mẫu |
| 2 (45') | §3.5–§6 | E4, E5 | viết p99 toàn service mà không cần tra |
| 3 (75') | §7–§10 | [lab/](./lab/README.md), E6–E8 | 10 câu PromQL, mỗi câu nói được nó trả lời gì |

**Hướng tiếp cận:** viết câu hỏi bằng tiếng Việt trước, rồi dịch từ trong ra ngoài: chọn chuỗi → `rate` → `sum by` → chia. Mỗi lớp chạy thử một lần.

## 1. Vấn đề: tại sao phải biết cái này?

Dashboard ghi p99 = 180 ms: trung bình p99 của 10 pod. Một pod ở 1.700 ms, chín pod kia ở 12 ms. Con số 180 không mô tả ai cả. Người dùng thấy p99 thật *khác hẳn*.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** công tơ điện. Nó chỉ tăng, và người ghi điện đi từng nhà đọc số. "Tháng này dùng bao nhiêu" là hiệu hai lần đọc. Thay công tơ mới thì số về 0; người ghi thấy số *nhỏ hơn* lần trước và hiểu ngay là công tơ đã thay.

```mermaid
flowchart LR
    A1["pod 1 /actuator/prometheus"] --> P["Prometheus<br/>scrape 15s → TSDB"]
    A2["pod 2"] --> P
    K["Kubernetes API<br/>service discovery"] -.->|"danh sách pod"| P
    P --> R["recording rules"]
    P --> AL["alert rules → Alertmanager"]
    P --> G["Grafana (PromQL)"]
```
**Chỗ ẩn dụ không còn đúng:** công ty điện cần từng số chính xác. Prometheus chấp nhận mất vài mẫu; nó dành cho *xu hướng và cảnh báo*, không dùng để tính tiền.

## 3. Cơ chế bên trong

### 3.1 Pull
Được: biết ngay app chết (`up == 0`), app không cần biết Prometheus ở đâu, mở `/metrics` bằng trình duyệt là xem được. Mất: job ngắn sống 5 giây có thể không bao giờ được hỏi (dùng Pushgateway, chỉ cho batch), và Prometheus phải *tới được* app.

Một chuỗi = tên + tổ hợp nhãn. Mẫu = (thời điểm, số thực).

### 3.2 Bốn loại
| Loại | Ví dụ | Đọc bằng |
| :--- | :--- | :--- |
| Counter | `http_server_requests_seconds_count` | `rate()`, `increase()` |
| Gauge | `hikaricp_connections_active` | trực tiếp, `max_over_time` |
| Histogram | `..._bucket{le="0.1"}` + `_sum` + `_count` | `histogram_quantile` |
| Summary | `{quantile="0.99"}` tính sẵn *trong app* | chỉ xem cho từng pod, **không gộp được** |

Thùng của histogram **cộng dồn**: `le="0.5"` đếm mọi request ≤ 0,5 giây, gồm cả những cái ≤ 0,1.

**Native histogram** (Prometheus mới) tự chia thùng theo cấp số nhân, một chuỗi thay cho hàng chục, chính xác hơn; cần bật và client hỗ trợ.

### 3.3 Counter reset được xử lý thế nào?
Pod khởi động lại → counter về 0. `rate`/`increase` đi qua các mẫu liền nhau; gặp mẫu *nhỏ hơn* mẫu trước thì coi là đã reset và cộng phần giá trị trước đó vào.
```text
mẫu:    100   130   160 |  10   40        (reset sau 160)
tăng:       +30   +30   +10  +30  = 100   (không phải 40 − 100 = −60)
```
Hai hệ quả:
1. **`rate` trước, `sum` sau.** `rate(sum(x)[5m])`: tổng của 10 pod giảm nhẹ khi một pod reset, hàm hiểu nhầm là cả tổng bị reset → đỉnh giả khổng lồ.
2. Phần tăng giữa mẫu cuối và lúc chết bị mất (tối đa một chu kỳ scrape).

`increase()` còn *ngoại suy* ra hai mép cửa sổ, nên ra số lẻ như 3,07 lần. Bình thường.

### 3.4 rate hay irate?
`rate(x[5m])`: tốc độ trung bình trong 5 phút, mượt, dùng cho cảnh báo và đa số biểu đồ. `irate`: chỉ hai mẫu cuối, nhạy, dùng khi soi đỉnh ngắn; không dùng cho cảnh báo.

Cửa sổ phải chứa ít nhất 2 mẫu, thực tế ≥ 4 × chu kỳ scrape: scrape 15 giây → `[1m]` trở lên. Grafana có `$__rate_interval` tính sẵn.

### 3.5 Vì sao không tính trung bình của percentile?
Percentile là *vị trí* trong danh sách đã sắp xếp, không phải một lượng cộng được. Mỗi pod chỉ gửi "số thứ 99%" thì thông tin về phân bố đã mất.

Ví dụ: pod A: 1.000 request, p99 = 10 ms. Pod B: 10 request, p99 = 2.000 ms. Trung bình 1.005 ms. Thật: 1.010 request, vị trí 99% là request thứ 1.000 → khoảng 10 ms. Đảo lại lưu lượng thì con số trung bình y nguyên mà sự thật là 2.000 ms.

Thùng thì cộng được, vì mỗi thùng là *số đếm*:
```promql
histogram_quantile(0.99, sum by (le) (rate(http_server_requests_seconds_bucket[5m])))
```
Phải giữ `le` trong `sum by`. Kết quả là *nội suy* trong một thùng: thùng 0,5–1 giây mà p99 rơi vào đó thì sai số có thể tới vài trăm ms. Đặt ranh giới thùng **đúng tại ngưỡng SLO** (ví dụ 0,3 giây) để câu "bao nhiêu % dưới 300 ms" chính xác tuyệt đối:
```promql
sum(rate(http_server_requests_seconds_bucket{le="0.3"}[5m])) / sum(rate(http_server_requests_seconds_count[5m]))
```

### 3.6 Recording rule
Tính trước mỗi 30 giây, lưu thành chuỗi mới. Dùng khi: biểu thức nặng dùng ở nhiều dashboard, và làm nền cho cảnh báo SLO. Quy ước tên: `mức:metric:phép tính`, ví dụ `service:http_requests:rate5m`.

## 4. Code minh họa

### 4.1 Sai
```promql
rate(sum(http_server_requests_seconds_count)[5m:])     -- reset thành đỉnh giả
avg(http_server_requests_seconds{quantile="0.99"})     -- trung bình của percentile
http_server_requests_seconds_count > 10000             -- ngưỡng trên counter thô: sớm muộn cũng vượt
```

### 4.2 Đúng: Spring Boot + Micrometer
```yaml
management:
  endpoints: { web: { exposure: { include: [health, prometheus] } } }
  server: { port: 8081 }
  metrics:
    tags: { application: orders }
    distribution:
      percentiles-histogram: { http.server.requests: true }
      slo: { http.server.requests: "100ms, 300ms, 1s" }
      minimum-expected-value: { http.server.requests: 5ms }
      maximum-expected-value: { http.server.requests: 10s }
```
```java
public final class PaymentMetrics {
    private final MeterRegistry registry;

    public PaymentMetrics(MeterRegistry registry, BlockingQueue<?> pending) {
        this.registry = registry;
        Gauge.builder("payment.pending", pending, BlockingQueue::size).register(registry);
    }

    public void recordOutcome(PaymentOutcome outcome) {
        registry.counter("payment.completed", "outcome", outcome.name().toLowerCase(Locale.ROOT)).increment();   // enum: tập giá trị đóng
    }
}
```
`payment.completed` thành `payment_completed_total` bên Prometheus. Đừng bật `percentiles` (summary) thay cho `percentiles-histogram`.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Thùng ở 300 ms | đúng con số cam kết với khách | tỉ lệ chính xác, không nội suy |
| Nhãn từ enum | thêm loại kết quả phải qua review | cardinality có trần |
| Cổng 8081 riêng | số liệu nội bộ không ra internet | chặn bằng NetworkPolicy/SG |

### 4.3 Mười câu dùng hằng ngày
```promql
up == 0                                                                                    # ai chết
sum(rate(http_server_requests_seconds_count[5m]))                                          # rps
sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m])) / sum(rate(http_server_requests_seconds_count[5m]))   # tỉ lệ lỗi
histogram_quantile(0.99, sum by (le, uri) (rate(http_server_requests_seconds_bucket[5m]))) # p99 theo endpoint
topk(5, sum by (uri) (rate(http_server_requests_seconds_sum[5m])))                         # endpoint tốn thời gian nhất
hikaricp_connections_pending > 0                                                           # chờ connection
sum by (pod) (rate(jvm_gc_pause_seconds_sum[5m]))                                          # phần thời gian dừng GC
increase(kube_pod_container_status_restarts_total[1h]) > 3
predict_linear(node_filesystem_avail_bytes[6h], 24*3600) < 0                               # đầy đĩa trong 24 giờ
sum(rate(x_total[5m])) / sum(rate(x_total[5m] offset 1w))                                  # so với tuần trước
```

### 4.4 Legacy corner
App không có Micrometer: JMX exporter (Java agent) biến MBean thành metric; nginx/postgres/node có exporter riêng; hệ nằm sau tường lửa một chiều: Prometheus cục bộ + `remote_write` ra ngoài.

## 5. Quan sát & đo đạc
Tự giám sát: `prometheus_tsdb_head_series`, `scrape_duration_seconds`, `up`. Và **dead man's switch**: một cảnh báo *luôn kêu* gửi tới dịch vụ ngoài; nó im là Prometheus chết.

## 6. Trade-offs & khi nào KHÔNG dùng
Không dùng cho: tính tiền, kiểm toán, sự kiện từng khách. Một Prometheus lưu trên một máy, thường 15–30 ngày; lâu hơn hoặc nhiều cluster thì Mimir/Thanos/VictoriaMetrics. HA = chạy *hai bản* cùng scrape, Alertmanager lọc trùng.

## 7. Cạm bẫy production
1. **Chia cho 0** khi không có traffic → NaN, cảnh báo im. Quyết định rõ muốn gì.
2. **Counter chưa từng tăng thì không tồn tại**: lỗi đầu tiên đi từ "không có" lên 1, `increase` ra 0. Khởi tạo về 0 lúc bật app.
3. **`{status!~"2.."}`** tính cả 4xx của khách là lỗi của mình.
4. **Hai vế phép chia khác nhãn** → kết quả rỗng, không báo lỗi. Dùng `on()/ignoring()`.
5. **`uri` là đường dẫn thật** thay vì mẫu `/orders/{id}` → [OBS-03](../03-cardinality/README.md).
6. **Cửa sổ `rate` ngắn hơn hai lần scrape** → biểu đồ đứt quãng.

## 8. Liên hệ thực tế công việc
- Tìm một ô "p99" trên dashboard đang dùng. Mở câu truy vấn: nó cộng thùng hay trung bình percentile?

## 9. Self-check — Explain-back
1. Vì sao `rate` trước `sum`?
2. Percentile sai ở đâu khi lấy trung bình? Cho ví dụ số.
3. Histogram khác summary ở điểm quyết định nào?
4. Vì sao đặt ranh giới thùng tại ngưỡng SLO?
5. Pull cho biết điều gì mà push không cho?

## 10. Cheatsheet 1 trang
- counter → `rate`; gauge → đọc; histogram → `histogram_quantile(q, sum by (le,…)(rate(..._bucket[5m])))`.
- Cửa sổ ≥ 4× scrape.
- Tỉ lệ = sum(rate(xấu)) / sum(rate(tất cả)).
- Recording rule: `level:metric:op`.
- Dead man's switch.

## 11. Tài liệu tham khảo
- Prometheus: [Metric types](https://prometheus.io/docs/concepts/metric_types/) · [Histograms and summaries](https://prometheus.io/docs/practices/histograms/) · [Query functions](https://prometheus.io/docs/prometheus/latest/querying/functions/) · [Recording rules](https://prometheus.io/docs/practices/rules/).
- [Micrometer Prometheus](https://docs.micrometer.io/micrometer/reference/implementations/prometheus.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [OBS-03](../03-cardinality/README.md)
