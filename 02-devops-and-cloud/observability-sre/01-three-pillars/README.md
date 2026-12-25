---
id: OBS-01
title: "Observability vs Monitoring & 3 trụ cột"
domain: 02-devops-and-cloud/observability-sre
phase: Y2Q4
kind: lesson
status: draft
prerequisites: []
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# OBS-01 · Observability vs Monitoring & 3 trụ cột

> **TL;DR** — **Monitoring** trả lời câu hỏi bạn đã biết trước ("có hỏng không?"). **Observability** là khả năng trả lời câu *chưa nghĩ ra* ("vì sao chỉ khách ở Đà Nẵng dùng app 3.2 bị chậm?") mà không cần deploy thêm mã.
> - Metric: rẻ, có xu hướng, mất chi tiết. Log: chi tiết, đắt. Trace: thời gian nằm ở đâu.
> - Giá trị lớn nhất ở chỗ *nối* ba thứ: từ đỉnh trên biểu đồ → trace ví dụ → log của đúng request đó.
> - Cái nối là `traceId` và bộ nhãn chung.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | Observability & SRE |

**Phạm vi bắt buộc**
- metrics, logs, traces
- known unknowns vs unknown unknowns
- high cardinality events
- correlation giữa 3 trụ cột

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Monitoring khác observability ở đâu? → §3.1
- Khi nào dùng log, khi nào dùng metric? → §3.3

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

## 🗓️ Lộ trình học bài này (1 buổi đọc + 1 buổi thực hành)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (45') | §1–§3 | E1, E2, E3 | với một câu hỏi bất kỳ, chọn được tín hiệu và nói vì sao |
| 2 (60') | §4–§10 | E4–E8 | kể đường đi 4 bước từ cảnh báo tới dòng log gây lỗi |

**Hướng tiếp cận:** lấy *ba câu hỏi thật* bạn từng phải trả lời trong sự cố. Với mỗi câu: tín hiệu nào trả lời, có sẵn không, mất bao lâu. Bài này là khung cho 11 bài sau.

## 1. Vấn đề: tại sao phải biết cái này?

40 dashboard, 300 cảnh báo. Khách báo "đặt hàng chậm". CPU xanh, RAM xanh, tỉ lệ lỗi 0,1%. Ba tiếng sau mới biết: chỉ đơn có *trên 50 dòng hàng* bị chậm. Không dashboard nào hỏi câu đó, vì trước hôm nay không ai nghĩ tới.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** khám sức khỏe. *Metric* là nhiệt độ, huyết áp: đo liên tục, rẻ, biết *có bệnh*. *Trace* là phim chụp: thấy *chỗ nào*. *Log* là lời kể của bệnh nhân: biết *chuyện gì đã xảy ra*. Bác sĩ giỏi không chọn một thứ; họ đi từ nhiệt độ tới phim tới lời kể.

```mermaid
flowchart LR
    A["cảnh báo<br/>SLO đang cháy"] --> M["metric<br/>từ khi nào, endpoint nào, bản nào"]
    M -->|"exemplar"| T["trace<br/>4,2 s nằm ở inventory"]
    T -->|"traceId"| L["log<br/>timeout sau 3 lần thử, sku=…"]
    L --> F["nguyên nhân"]
```
**Chỗ ẩn dụ không còn đúng:** bác sĩ hỏi thêm được bất cứ lúc nào. Request đã qua thì thứ gì không ghi lại là mất hẳn.

## 3. Cơ chế bên trong

### 3.1 Monitoring khác observability ở đâu?
| | Monitoring | Observability |
| :--- | :--- | :--- |
| Câu hỏi | đặt trước | nảy ra lúc sự cố |
| Dạng lỗi | **known unknowns**: "biết đĩa có thể đầy, không biết khi nào" | **unknown unknowns**: "chưa hình dung ra kiểu lỗi này" |
| Công cụ | ngưỡng, dashboard, cảnh báo | dữ liệu nhiều chiều, cắt lát tự do |
| Đầu ra | "có vấn đề" | "vấn đề là thế này" |

Không thay thế nhau: monitoring *đánh thức* bạn, observability giúp bạn *về ngủ lại*. Và observability là **tính chất của hệ thống**, không phải sản phẩm mua về. Phép thử: *trả lời được một câu hỏi mới mà không phải thêm log rồi deploy không?*

### 3.2 Ba tín hiệu
| | Metric | Log | Trace |
| :--- | :--- | :--- | :--- |
| Là gì | số, gộp theo thời gian | sự kiện rời rạc | cây các chặng của một request |
| Giá tăng theo | số *tổ hợp nhãn* | số request × kích thước | số request × số chặng × tỉ lệ lấy mẫu |
| Giữ | tháng–năm | ngày–tuần | ngày |
| Mạnh | xu hướng, cảnh báo | chi tiết, kiểm toán | quan hệ, thời gian |
| Yếu | không biết *ai* | khó gộp, tốn kém | lấy mẫu nên có thể thiếu |

Phép tính nên làm một lần: 1.000 request/giây × 5 dòng log × 500 byte = 2,5 MB/giây ≈ **216 GB mỗi ngày**. Metric cho cùng lượng đó: vài nghìn chuỗi, dưới 100 MB mỗi ngày, *không phụ thuộc* số request.

Tín hiệu thứ tư đang phổ biến dần: **continuous profiling**, chỉ ra *dòng mã nào* tốn CPU.

### 3.3 Khi nào dùng log, khi nào dùng metric?
Hỏi: *mình cần tổng hợp hay cần một trường hợp cụ thể?*

- "Bao nhiêu? Tăng hay giảm? Có vượt ngưỡng?" → **metric**.
- "Chuyện gì đã xảy ra với đơn 8812?" → **log**.
- "Chậm ở đâu?" → **trace**.

Dấu hiệu dùng sai:
- Cảnh báo bằng cách đếm dòng log → chậm, đắt, vỡ khi ai đó sửa câu chữ. Thêm một counter.
- Metric có nhãn `orderId` → nổ cardinality ([OBS-03](../03-cardinality/README.md)). Đó là log.
- Log "bắt đầu hàm X", "kết thúc hàm X" → đó là trace.

Một việc thường cần *cả hai*: thanh toán thất bại → `payment_failed_total{reason="insufficient_funds"}` để cảnh báo, và một dòng log có `orderId`, `reason`, `traceId` để điều tra.

### 3.4 Sự kiện rộng, cardinality cao
Thay vì 12 dòng log cho một request, ghi **một sự kiện** lúc kết thúc với 30–50 trường: `route, status, durationMs, customerTier, region, appVersion, itemCount, dbCalls, dbMs, cacheHit, featureFlags, traceId`. Câu "chỉ đơn trên 50 dòng" trở thành một phép lọc `itemCount > 50`. Đây là thứ thật sự cho bạn trả lời unknown unknowns.

Các trường nhiều giá trị khác nhau (`customerId`) chính là trường *có giá trị nhất* khi điều tra, và là trường *cấm* đặt làm nhãn metric. Vì vậy cần cả hai kho.

### 3.5 Nối ba thứ
1. **`traceId` trong mọi dòng log** (MDC, [OBS-05](../05-structured-logging-loki/README.md)).
2. **Exemplar:** metric histogram kèm `traceId` của vài request mẫu; bấm vào điểm trên biểu đồ để mở trace.
3. **Tên thống nhất:** `service`, `env`, `version` giống hệt ở cả ba. Gọi là `app` ở chỗ này, `service_name` ở chỗ kia là mất đường nối.
4. **Mốc deploy** trên biểu đồ: câu hỏi đầu tiên luôn là "vừa đổi gì?".

OpenTelemetry chuẩn hóa tên và cách truyền, nên đổi nhà cung cấp mà không sửa mã.

## 4. Code minh họa

### 4.1 Sai
```java
log.info("start placeOrder");
log.info("user: " + userId);
log.info("done");                       // ba dòng rời, trộn với 1.000 request khác, không nối được
```

### 4.2 Đúng: một sự kiện rộng + metric
```java
public final class OrderTelemetry {
    private static final Logger log = LoggerFactory.getLogger(OrderTelemetry.class);
    private final MeterRegistry meters;

    public OrderTelemetry(MeterRegistry meters) {
        this.meters = meters;
    }

    public PlacedOrder observe(PlaceOrder command, Supplier<PlacedOrder> action) {
        long start = System.nanoTime();
        String outcome = "error";
        try {
            PlacedOrder order = action.get();
            outcome = "success";
            return order;
        } catch (OutOfStockException e) {
            outcome = "out_of_stock";
            throw e;
        } finally {
            Duration elapsed = Duration.ofNanos(System.nanoTime() - start);
            meters.timer("orders.place", "outcome", outcome).record(elapsed);      // nhãn: ít giá trị
            log.atInfo()
                    .addKeyValue("event", "order_placed")
                    .addKeyValue("outcome", outcome)
                    .addKeyValue("durationMs", elapsed.toMillis())
                    .addKeyValue("customerId", command.customerId())               // nhiều giá trị: chỉ ở log
                    .addKeyValue("itemCount", command.items().size())
                    .log("order placement finished");
        }
    }
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `out_of_stock` tách khỏi `error` | hết hàng không phải sự cố, đừng gọi người dậy | nhãn có tập giá trị cố định |
| `itemCount`, `customerId` ở log | trả lời được "ai, đơn cỡ nào" | không tạo thêm chuỗi metric |
| Một dòng cuối | đọc một dòng biết cả request | ít dung lượng, lọc được |

### 4.3 Legacy corner
App cũ log văn bản tự do, không sửa được: agent (Alloy/Fluent Bit) phân tích bằng regex thành trường; nginx phía trước đã cho sẵn RED metric từ access log; OpenTelemetry Java agent gắn vào JVM 8+ cho trace mà không sửa mã. Ba việc đó cho 70% khả năng quan sát trong một ngày.

## 5. Quan sát & đo đạc
Đo chính hệ quan sát:
- **MTTD** (lúc hỏng → lúc biết), và ai báo trước: cảnh báo hay khách hàng.
- **Thời gian tới câu trả lời đầu tiên**: từ nhận cảnh báo tới "vấn đề ở service X".
- Tỉ lệ sự cố phải *thêm log rồi deploy* mới hiểu. Mục tiêu: giảm dần về 0.
- Chi phí quan sát trên chi phí hạ tầng; thường được nhắc ở khoảng 10–30%, vượt thì xem lại lượng log.

## 6. Trade-offs & khi nào KHÔNG dùng
Một monolith, 10 request/giây: log có cấu trúc + vài metric + kiểm tra từ bên ngoài. Trace phân tán chưa cần khi chưa phân tán.

Thứ tự đầu tư: kiểm tra từ ngoài (uptime) → RED metric → log có cấu trúc → trace → profiling.

## 7. Cạm bẫy production
1. **Mua công cụ rồi gọi là observability**, dữ liệu vẫn nghèo.
2. **Ba hệ ba bộ tên** → không nối được.
3. **Ghi mọi thứ "cho chắc"** → hóa đơn lớn, tìm chậm, rồi bị cắt đúng thứ cần.
4. **Hệ quan sát chạy chung cluster** với thứ nó quan sát → chết cùng nhau.
5. **Đồng hồ các máy lệch nhau** → thứ tự log sai.
6. **Dữ liệu cá nhân trong log.**

## 8. Liên hệ thực tế công việc
- Sự cố gần nhất: câu hỏi nào mất nhiều thời gian nhất để trả lời? Trường dữ liệu nào, nếu có sẵn, đã rút nó xuống một phút?

## 9. Self-check — Explain-back
1. Known unknown và unknown unknown: mỗi loại một ví dụ của bạn?
2. Giá của metric và log tăng theo cái gì?
3. Khi nào một việc cần cả metric lẫn log?
4. Ba cách nối các tín hiệu?
5. Phép thử một câu để biết hệ thống "quan sát được"?

## 10. Cheatsheet 1 trang
- Metric = có bệnh; trace = ở đâu; log = chuyện gì.
- Nhãn ít giá trị → metric; nhiều giá trị → log/trace.
- Một sự kiện rộng cho mỗi request.
- `traceId`, `service`, `env`, `version` ở khắp nơi.
- Đánh dấu deploy trên biểu đồ.

## 11. Tài liệu tham khảo
- Google, *SRE Book*: [Monitoring distributed systems](https://sre.google/sre-book/monitoring-distributed-systems/).
- Majors, Fong-Jones, Miranda, *Observability Engineering*. · [OpenTelemetry concepts](https://opentelemetry.io/docs/concepts/) · Charity Majors, [Observability: a manifesto](https://www.honeycomb.io/blog/observability-a-manifesto).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [OBS-02](../02-prometheus-promql/README.md)
