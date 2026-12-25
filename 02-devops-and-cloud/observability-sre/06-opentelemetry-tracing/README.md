---
id: OBS-06
title: "Distributed tracing với OpenTelemetry"
domain: 02-devops-and-cloud/observability-sre
phase: Y2Q4
kind: lesson
status: draft
prerequisites: [OBS-05]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# OBS-06 · Distributed tracing với OpenTelemetry

> **TL;DR** — Trace là *cây các chặng* của một request. Mỗi chặng là một **span** có cha, bắt đầu, kết thúc.
> - Thứ nối các service là một header: `traceparent`. Ai làm rơi nó, trace đứt ở đó.
> - Java agent cho 80% giá trị mà không sửa mã. Thêm span tay cho *bước nghiệp vụ*, không cho từng method.
> - Head sampling quyết định lúc *bắt đầu* (rẻ, có thể bỏ lỡ lỗi). Tail sampling quyết định khi *đã xong* (giữ được lỗi, tốn RAM và phải gom đủ span).
> - Đọc trace: tìm khoảng *trống*, chuỗi *lặp lại* (N+1), và đường găng.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | Observability & SRE |
| **Tiên quyết** | [OBS-05](../05-structured-logging-loki/README.md) |

**Phạm vi bắt buộc**
- span, trace, context propagation (W3C traceparent)
- auto vs manual instrumentation
- Java agent
- sampling
- Tempo/Jaeger
- trace qua Kafka

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Trace bị đứt giữa 2 service vì sao? → §3.3
- Head sampling vs tail sampling? → §3.5

**Ý tưởng lab / demo**
- Trace xuyên 3 service + Kafka với OTel Java agent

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
| 1 (45') | §1–§3.4 | E1, E2, E3 | đọc `traceparent` bằng mắt; kể 5 chỗ trace hay đứt |
| 2 (45') | §3.5–§6 | E4, E5 | chọn chiến lược lấy mẫu và tính được số trace giữ lại |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | một trace đi qua 3 service và Kafka |

**Hướng tiếp cận:** gắn agent trước, *nhìn* trace của hệ mình 30 phút trước khi viết dòng mã nào. Gần như ai cũng thấy ngay một điều không ngờ.

## 1. Vấn đề: tại sao phải biết cái này?

Đặt hàng mất 3,2 giây, qua 6 service. Mỗi đội nhìn dashboard của mình: "bên tôi p99 200 ms". Ai cũng đúng: `orders` gọi `pricing` *14 lần tuần tự*. Không đội nào thấy, vì không ai nhìn *một request* từ đầu tới cuối.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** mã vận đơn. Mỗi trạm quét mã, ghi giờ vào và giờ ra. Ghép lại thành hành trình. Trạm nào dán đè mã mới thì từ đó trở đi là một gói hàng khác.

```mermaid
gantt
    title Một trace: đặt hàng 420 ms
    dateFormat x
    axisFormat %L
    section gateway
    POST /orders            :0, 420
    section orders
    placeOrder              :10, 410
    SELECT customer         :15, 25
    section pricing
    GET /prices (×3 tuần tự) :30, 120
    GET /prices              :125, 215
    GET /prices              :220, 310
    section kafka
    publish order.placed    :380, 400
```
**Chỗ ẩn dụ không còn đúng:** kiện hàng đi một đường. Request rẽ nhánh song song: tổng thời gian các span có thể lớn hơn thời gian của trace, và chỉ các span trên *đường găng* mới đáng tối ưu.

## 3. Cơ chế bên trong

### 3.1 Span
`traceId` (16 byte) chung cả cây; `spanId` (8 byte) riêng; `parentSpanId`; tên; bắt đầu/kết thúc; loại (`SERVER, CLIENT, PRODUCER, CONSUMER, INTERNAL`); thuộc tính (`http.route`, `db.system`); sự kiện; trạng thái.

Tên span phải ít giá trị: `GET /orders/{id}`, không phải `GET /orders/8812`. `8812` là thuộc tính.

### 3.2 Truyền ngữ cảnh: W3C traceparent
```text
traceparent: 00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01
             │  └ trace-id                        └ parent span-id  └ 01 = được lấy mẫu
```
Trong tiến trình: `Context` theo thread. Giữa tiến trình: header HTTP, metadata gRPC, header của message Kafka.

**Baggage** truyền thêm cặp khóa–giá trị (ví dụ `tenant`) theo cùng đường. Nó đi tới *mọi* nơi, kể cả đối tác: không để dữ liệu nhạy cảm.

### 3.3 Trace bị đứt giữa 2 service vì sao?
| Nguyên nhân | Dấu hiệu |
| :--- | :--- |
| Một service không được gắn (agent, thư viện) | trace nhảy cóc, có khoảng trống |
| Proxy/gateway bỏ header lạ | đứt đúng tại gateway |
| Hai định dạng: một bên B3, một bên W3C | hai trace riêng. Cấu hình `OTEL_PROPAGATORS=tracecontext,b3` |
| Đổi thread không mang ngữ cảnh: executor tự viết, callback của thư viện lạ | span con thành gốc mới *trong cùng* service |
| HTTP client agent không hỗ trợ | thiếu span CLIENT |
| Hàng đợi/DB làm trung gian (outbox!) | consumer tạo trace mới |
| **Lấy mẫu không thống nhất**: mỗi bên tự quyết | thiếu ngẫu nhiên từng mảnh. Dùng `parentbased_…` |
| Lệch đồng hồ | không đứt, nhưng con "bắt đầu trước" cha |

Cách tìm: gọi bằng `curl -H 'traceparent: 00-…-01'` với ID tự đặt, rồi in header nhận được ở từng chặng. Chặng đầu tiên thấy ID khác là thủ phạm.

### 3.4 Tự động và thủ công
**Java agent** (`-javaagent:opentelemetry-javaagent.jar`): sửa bytecode lúc nạp lớp, gắn sẵn cho Spring MVC, JDBC, Kafka, HTTP client, executor. Không sửa mã; thêm vài giây khởi động và ít CPU/RAM (đo cho app của bạn).

**Thủ công** cho thứ agent không biết: bước nghiệp vụ ("tính khuyến mãi"), và *thuộc tính* giúp lọc: `order.item_count`, `customer.tier`. Quy tắc: thêm thuộc tính vào span có sẵn thường giá trị hơn thêm span.

### 3.5 Head sampling vs tail sampling?
| | Head | Tail |
| :--- | :--- | :--- |
| Quyết định | ở span gốc, trước khi biết kết quả | ở Collector, sau khi trace xong |
| Dựa vào | xác suất | lỗi, chậm, endpoint, thuộc tính |
| Giá | rẻ: span bị bỏ không được gửi | mọi span vẫn phải gửi tới Collector và giữ trong RAM ~10–30 giây |
| Mất | lỗi hiếm: 1% lấy mẫu → 99% lỗi không có trace | |
| Bẫy | tỉ lệ khác nhau giữa service | *mọi span của một trace* phải về cùng một Collector (cần lớp cân bằng theo traceId) |

Phép tính: 2.000 rps, 0,1% lỗi. Head 1%: giữ 20 trace/giây, trong đó 0,02 trace lỗi/giây, tức một trace lỗi mỗi 50 giây. Tail "100% lỗi + 100% trên 1 giây + 1% còn lại": cả 2 trace lỗi mỗi giây, tổng vẫn khoảng 22 (cộng phần chậm).

Khởi đầu: lưu lượng nhỏ thì giữ 100%. Rồi head theo tỉ lệ. Rồi tail khi thật sự bị thiếu trace lỗi.

### 3.6 Trace qua Kafka
Producer ghi `traceparent` vào header message; consumer đọc ra. Hai cách nối: **cha–con** (một trace dài, hợp khi xử lý ngay) hoặc **link** (trace mới, có liên kết ngược; hợp khi xử lý theo lô: một lần poll chứa message của 500 trace khác nhau).

**Outbox** ([DIST-11](../../../01-software-engineering/distributed-systems/11-outbox-pattern/README.md)): request ghi vào bảng, tiến trình khác đẩy sang Kafka. Ngữ cảnh mất ở bảng: thêm cột `traceparent`, relay chép vào header.

## 4. Code minh họa

### 4.1 Sai
```java
Span span = tracer.spanBuilder("order " + orderId).startSpan();     // tên có ID
doWork();                                                            // ném lỗi → span không bao giờ đóng, không thành cha của ai
span.end();
```

### 4.2 Đúng: chạy với agent
```bash
java -javaagent:opentelemetry-javaagent.jar \
  -Dotel.service.name=orders \
  -Dotel.exporter.otlp.endpoint=http://localhost:4318 \
  -Dotel.traces.sampler=parentbased_traceidratio -Dotel.traces.sampler.arg=0.1 \
  -Dotel.resource.attributes=deployment.environment.name=prod,service.version=1.4.2 \
  -jar orders.jar
```
Span nghiệp vụ:
```java
public final class PromotionService {
    private static final AttributeKey<Long> ITEM_COUNT = AttributeKey.longKey("order.item_count");
    private final Tracer tracer = GlobalOpenTelemetry.getTracer("com.acme.orders");

    public Money applyPromotions(Order order) {
        Span span = tracer.spanBuilder("applyPromotions").setAttribute(ITEM_COUNT, order.items().size()).startSpan();
        try (Scope ignored = span.makeCurrent()) {
            return calculate(order);
        } catch (RuntimeException e) {
            span.recordException(e);
            span.setStatus(StatusCode.ERROR);
            throw e;
        } finally {
            span.end();
        }
    }
}
```
Tail sampling ở Collector:
```yaml
processors:
  tail_sampling:
    decision_wait: 15s
    num_traces: 50000
    policies:
      - { name: errors, type: status_code, status_code: { status_codes: [ERROR] } }
      - { name: slow, type: latency, latency: { threshold_ms: 1000 } }
      - { name: rest, type: probabilistic, probabilistic: { sampling_percentage: 1 } }
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Agent trước, mã sau | có giá trị trong một ngày | phủ mọi thư viện phổ biến |
| `parentbased` | không có trace mất mảnh | theo quyết định của gốc |
| Qua Collector, không gửi thẳng kho | đổi kho không deploy lại app | lọc, che, lấy mẫu một chỗ |

### 4.3 Legacy corner
Java 8 vẫn dùng được agent. App không thể gắn: ít nhất *chuyển tiếp* `traceparent` để hai đầu nối được, có khoảng trống nhưng cùng một trace. Hệ dùng Zipkin/B3: bật cả hai propagator trong lúc chuyển.

## 5. Quan sát & đo đạc
Ba hình cần nhận ra trong một cái liếc:
1. **Bậc thang** nhiều span ngắn nối đuôi → N+1 hoặc nên gọi song song.
2. **Khoảng trống** giữa hai span con → CPU trong mã, GC, chờ pool, chờ khóa.
3. **Một thanh dài** → phụ thuộc chậm, hoặc chờ khóa trong DB.

Theo dõi chất lượng: % trace có gốc đúng là gateway; % span mồ côi (cha không tồn tại); `otelcol_processor_dropped_spans`.

## 6. Trade-offs & khi nào KHÔNG dùng
Một monolith: profiler và log theo request cho nhiều hơn; trace vẫn hữu ích để thấy N+1. Chi phí chính là lưu trữ span: 100% × 40 span × 2.000 rps = 80.000 span/giây.

Trace đã lấy mẫu **không** dùng để tính tỉ lệ lỗi hay p99; dùng metric, hoặc `spanmetrics` tính *trước* khi lấy mẫu.

## 7. Cạm bẫy production
1. **Câu SQL có giá trị, header Authorization trong thuộc tính span.**
2. **Hai agent cùng lúc** (APM + OTel) → bytecode giẫm nhau.
3. **Tail sampling sau nhiều Collector không cân theo traceId** → quyết định trên trace thiếu.
4. **Collector chết** → agent giữ hàng đợi rồi bỏ span; app không chết, nhưng mất dữ liệu trong im lặng.
5. **Span cho mỗi phần tử vòng lặp** → trace 50.000 span không mở nổi.
6. **Chuyển tiếp `traceparent` và baggage ra đối tác.**

## 8. Liên hệ thực tế công việc
- Chọn API chậm nhất của bạn. Đoán số lời gọi DB/HTTP nó tạo ra. Rồi gắn agent ở máy mình và đếm.

## 9. Self-check — Explain-back
1. Bốn phần của `traceparent`?
2. Năm nguyên nhân làm trace đứt?
3. Vì sao head sampling bỏ lỡ lỗi hiếm? Cho phép tính.
4. Khi nào dùng link thay cha–con với Kafka?
5. "Bậc thang" trong trace gợi ý gì?

## 10. Cheatsheet 1 trang
- `-javaagent`, `OTEL_SERVICE_NAME`, OTLP 4317 (gRPC)/4318 (HTTP).
- Tên span ít giá trị; ID vào thuộc tính.
- `parentbased_*` ở mọi service.
- Head rẻ, tail giữ lỗi.
- Outbox: lưu `traceparent` vào bảng.

## 11. Tài liệu tham khảo
- [W3C Trace Context](https://www.w3.org/TR/trace-context/) · OpenTelemetry: [Java agent](https://opentelemetry.io/docs/zero-code/java/agent/) · [Sampling](https://opentelemetry.io/docs/concepts/sampling/) · [Messaging spans](https://opentelemetry.io/docs/specs/semconv/messaging/messaging-spans/).
- [Grafana Tempo](https://grafana.com/docs/tempo/latest/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [OBS-07](../07-sli-slo-error-budget/README.md)
