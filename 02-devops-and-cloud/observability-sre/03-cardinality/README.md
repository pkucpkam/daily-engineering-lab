---
id: OBS-03
title: "Cardinality & chi phí metric"
domain: 02-devops-and-cloud/observability-sre
phase: Y2Q4
kind: lesson
status: draft
prerequisites: [OBS-02]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# OBS-03 · Cardinality & chi phí metric

> **TL;DR** — Giá của metric = số **chuỗi đang hoạt động** = *tích* số giá trị của các nhãn × số pod. Không liên quan tới số request.
> - Nhãn nào do *người dùng quyết định giá trị* (`userId`, URL thô, thông báo lỗi) là không có trần.
> - Histogram nhân thêm ~10–70 lần cho mỗi tổ hợp.
> - Tìm thủ phạm: `/api/v1/status/tsdb` hoặc `topk(10, count by (__name__)({__name__=~".+"}))`.
> - Phòng: giới hạn ở app, ở scrape (`sample_limit`), và ở review.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | Observability & SRE |
| **Tiên quyết** | [OBS-02](../02-prometheus-promql/README.md) |

**Phạm vi bắt buộc**
- label và số time series
- label nguy hiểm (userId, URL đầy đủ)
- phát hiện cardinality explosion

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Thêm label userId gây ra gì? → §3.2
- Tìm metric có cardinality cao nhất? → §3.4

**Ý tưởng lab / demo**
- Tạo cardinality explosion và đo memory Prometheus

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

## 🗓️ Lộ trình học bài này (1 buổi đọc + 1 buổi lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (45') | §1–§6 | E1, E2, E3, E4 | ước lượng được số chuỗi của một metric trước khi viết nó |
| 2 (60') | §7–§10 | [lab/](./lab/README.md), E5–E8 | tự gây nổ rồi tìm ra thủ phạm trong 2 phút |

**Hướng tiếp cận:** trước khi thêm nhãn, viết phép nhân. Chỉ một dòng, nhưng nó chặn được gần hết sự cố loại này.

## 1. Vấn đề: tại sao phải biết cái này?

Thứ Sáu, một PR thêm nhãn `userId` "để tiện lọc". Thứ Bảy, Prometheus dùng 60 GB RAM, OOM, khởi động lại, đọc lại WAL 20 phút, OOM tiếp. Trong lúc đó *mọi* cảnh báo của công ty im lặng.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** tủ hồ sơ. Mỗi tổ hợp nhãn là một *ngăn kéo* được mở và giữ mở. Thêm giấy vào ngăn có sẵn rất rẻ. Thêm ngăn mới thì tốn chỗ dù chỉ có một tờ. Nhãn `userId` là mỗi khách một dãy ngăn kéo riêng.

```mermaid
flowchart LR
    M["http_requests"] --> A["method: 4"]
    A --> B["× status: 6"]
    B --> C["× uri mẫu: 40"]
    C --> D["× pod: 20"]
    D --> E["= 19.200 chuỗi"]
    E --> F["× histogram 15 thùng<br/>= 288.000"]
    E --> G["× userId 50.000<br/>= 960 triệu 💥"]
```
**Chỗ ẩn dụ không còn đúng:** nhân các con số cho *trần trên*. Thực tế nhiều tổ hợp không xảy ra (GET không trả 201), nên số thật thường thấp hơn nhiều. Đo để biết.

## 3. Cơ chế bên trong

### 3.1 Vì sao đắt?
Mỗi chuỗi đang hoạt động giữ trong RAM: bộ nhãn, mục trong chỉ mục ngược, khối mẫu đang ghi. Cỡ vài KB mỗi chuỗi (thường được ước lượng 3–8 KB tính cả phần phụ; tự đo ở lab). Một triệu chuỗi ≈ vài GB. Mẫu thêm vào chuỗi có sẵn chỉ tốn 1–2 byte sau nén.

**Churn** (chuỗi chết và sinh mới) cũng tốn: mỗi lần deploy, nhãn `pod` đổi → toàn bộ chuỗi thay mới, bản cũ còn ở trong bộ nhớ tới lần cắt khối (khoảng 2–3 giờ). Deploy 10 lần một ngày thì con số thật cao gấp nhiều lần con số "tại một thời điểm".

### 3.2 Thêm label userId gây ra gì?
1. **Số chuỗi nhân với số người dùng.** 200 chuỗi × 50.000 = 10 triệu → hàng chục GB RAM.
2. **Không bao giờ giảm trong ngày:** người dùng ghé một lần cũng để lại chuỗi tới khi khối được cắt.
3. **App của bạn cũng phình:** Micrometer giữ mỗi tổ hợp thành một đối tượng, *không bao giờ xóa*. Rò bộ nhớ thật sự trong chính service.
4. **Trang `/metrics` thành hàng chục MB,** scrape quá hạn → `up = 0`, mất *cả* metric tốt.
5. **Truy vấn chậm hoặc bị từ chối,** nên thứ bạn muốn (lọc theo khách) cũng không dùng được.
6. **Hóa đơn:** dịch vụ quản lý tính tiền theo chuỗi.

Và nó không trả lời được câu hỏi: muốn biết *khách nào* thì dùng log/trace ([OBS-01](../01-three-pillars/README.md)). Muốn "top 10 khách gọi nhiều nhất" cho cảnh báo lạm dụng: app tự đếm bằng cấu trúc giới hạn (top-K) và chỉ xuất K.

### 3.3 Nhãn an toàn và nguy hiểm
| ✅ Tập đóng | ❌ Không có trần |
| :--- | :--- |
| `method`, `status`, `outcome` | `userId`, `orderId`, `email`, `sessionId` |
| `uri` dạng mẫu `/orders/{id}` | URL thô, query string |
| `region`, `tier`, `version` | IP khách, `traceId` |
| `errorType` = tên lớp exception | `errorMessage` ("timeout after 5021 ms") |
| tên bảng | câu SQL có tham số |

Nguyên tắc nhanh: *giá trị nhãn đến từ mã nguồn hay từ dữ liệu?* Từ dữ liệu thì cẩn thận. Tổng quan: dưới 10 giá trị thoải mái, 100 phải cân nhắc, trên 1.000 gần như luôn là sai.

Spring gắn sẵn `uri` dạng mẫu. Hai chỗ rò: request 404 (Spring gộp thành `/**` hoặc `NOT_FOUND`), và **RestTemplate/WebClient** khi bạn nối chuỗi URL thay vì dùng biến mẫu.

### 3.4 Tìm metric có cardinality cao nhất?
1. **Trang trạng thái** `http://prometheus:9090/tsdb-status` hoặc API `/api/v1/status/tsdb`: top metric, top nhãn, top cặp nhãn. Đọc thẳng từ chỉ mục, dùng được cả khi truy vấn đã quá tải.
2. **PromQL:**
```promql
topk(10, count by (__name__) ({__name__=~".+"}))                       -- nặng: chạy một lần, không đặt lên dashboard
topk(10, sum by (job) (scrape_samples_post_metric_relabeling))          -- job nào, rẻ
count(count by (uri) (http_server_requests_seconds_count))              -- nhãn uri có bao nhiêu giá trị
```
3. **Ở app:** `curl -s :8081/actuator/prometheus | grep -v '^#' | sed 's/{.*//;s/ .*//' | sort | uniq -c | sort -rn | head`.
4. **Đang tăng nhanh?** `rate(prometheus_tsdb_head_series_created_total[5m])`.

### 3.5 Xử lý khi đang nổ
1. **Chặn ở scrape** (vài phút, không cần đội app):
```yaml
metric_relabel_configs:
  - { action: labeldrop, regex: userId }
```
Chú ý: bỏ nhãn làm nhiều chuỗi *trùng nhau* trong một lần scrape → Prometheus báo lỗi mẫu trùng, giữ một và bỏ các cái khác: số liệu sai. Vì vậy với metric đang nổ, an toàn hơn là `action: drop` cả metric.
2. Bộ nhớ chỉ giảm sau khi khối được cắt; gấp thì tăng RAM tạm. Xóa dữ liệu bằng API `delete_series` không trả RAM ngay.
3. Sửa gốc ở app.

## 4. Code minh họa

### 4.1 Sai
```java
registry.counter("orders.failed", "customer", customerId, "error", e.getMessage()).increment();
restTemplate.getForObject("http://inventory/items/" + sku, Item.class);         // uri = /items/SKU-1, /items/SKU-2, …
```

### 4.2 Đúng
```java
registry.counter("orders.failed", "error", FailureKind.of(e).label()).increment();          // enum: 8 giá trị
restClient.get().uri("/items/{sku}", sku).retrieve().body(Item.class);                      // uri = /items/{sku}
```
Lưới an toàn cho cả app:
```java
@Configuration
public class MeterGuardConfig {
    @Bean
    MeterFilter limitUriTags() {
        return MeterFilter.maximumAllowableTags("http.client.requests", "uri", 100, MeterFilter.deny());
    }

    @Bean
    MeterFilter forbidUnboundedTags() {
        Set<String> forbidden = Set.of("userId", "orderId", "email", "traceId");
        return MeterFilter.deny(id -> id.getTags().stream().anyMatch(tag -> forbidden.contains(tag.getKey())));
    }
}
```
Lưới ở Prometheus:
```yaml
scrape_configs:
  - job_name: apps
    sample_limit: 20000          # vượt là bỏ CẢ lần scrape: app đó mất metric, Prometheus sống
    label_limit: 30
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `sample_limit` theo job | một đội sai không làm mù cả công ty | cô lập hỏng hóc |
| Enum thay cho message | biểu đồ lỗi đọc được | trần cố định |
| Bộ lọc cấm trong thư viện chung | người mới không cần biết bài này | chặn trước khi chuỗi sinh ra |

### 4.3 Legacy corner
Metric cũ đã có nhãn xấu và dashboard phụ thuộc: xuất *song song* metric mới, chuyển dashboard, rồi drop cái cũ. Hệ kiểu Graphite: mã khách nằm trong *tên* metric, cùng bệnh, khác chỗ.

## 5. Quan sát & đo đạc
```promql
prometheus_tsdb_head_series
sum by (job) (scrape_samples_scraped)
prometheus_target_scrapes_exceeded_sample_limit_total
```
Cảnh báo khi `head_series` tăng 30% so với hôm qua. CI: khởi động app, chạy bộ test tích hợp, đếm dòng ở `/metrics`, đỏ khi vượt ngân sách.

## 6. Trade-offs & khi nào KHÔNG dùng
Không phải cứ ít là tốt: gộp hết nhãn thì metric vô dụng lúc sự cố. Chi cho nhãn nào *đã từng dùng để trả lời câu hỏi thật*.

Cần cắt lát theo khách thật sự? Kho dạng cột (ClickHouse, các dịch vụ dựa trên sự kiện) chịu được cardinality cao vì tính theo sự kiện, không giữ chuỗi. Histogram: bỏ bớt thùng, hoặc native histogram.

## 7. Cạm bẫy production
1. **Nhãn `version` = mã commit** + deploy liên tục → churn.
2. **Histogram cho mọi `@Timed`** với 70 thùng mặc định.
3. **CronJob mới mỗi 5 phút** → nhãn `pod` mới mỗi lần.
4. **`sample_limit` đặt sát mức hiện tại** → endpoint mới làm mất toàn bộ metric của app.
5. **`labeldrop` bừa** → chuỗi trùng.
6. **Kẻ quét bot** gọi hàng nghìn URL lạ khi `uri` là đường dẫn thô.

## 8. Liên hệ thực tế công việc
- Chạy lệnh ở §3.4 mục 3 trên một service của bạn. Metric nào nhiều dòng nhất, có ai xem nó không?

## 9. Self-check — Explain-back
1. Viết công thức số chuỗi, thử với một metric của bạn.
2. Vì sao một khách ghé một lần vẫn tốn?
3. App bị ảnh hưởng thế nào, không chỉ Prometheus?
4. Vì sao `labeldrop` có thể làm sai số?
5. Nhãn đến từ mã nguồn hay từ dữ liệu: vì sao câu này đủ dùng?

## 10. Cheatsheet 1 trang
- Chuỗi = ∏ giá trị nhãn × pod (× thùng).
- Cấm: id, URL thô, message.
- `/tsdb-status`, `scrape_samples_scraped`, `head_series`.
- Nổ: `drop` metric → tăng RAM tạm → sửa app.
- Lưới: `MeterFilter`, `sample_limit`, ngân sách trong CI.

## 11. Tài liệu tham khảo
- Prometheus: [Naming & labels](https://prometheus.io/docs/practices/naming/) · [Instrumentation: labels](https://prometheus.io/docs/practices/instrumentation/#do-not-overuse-labels).
- Micrometer: [Meter filters](https://docs.micrometer.io/micrometer/reference/concepts/meter-filters.html) · Grafana Labs, [How to manage high cardinality metrics](https://grafana.com/blog/2022/10/20/how-to-manage-high-cardinality-metrics-in-prometheus-and-kubernetes/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [OBS-04](../04-grafana-red-use/README.md)
