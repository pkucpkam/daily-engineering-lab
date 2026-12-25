---
id: OBS-05
title: "Structured logging & Loki"
domain: 02-devops-and-cloud/observability-sre
phase: Y2Q4
kind: lesson
status: draft
prerequisites: [OBS-04]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# OBS-05 · Structured logging & Loki

> **TL;DR** — Log là *dữ liệu để truy vấn*, không phải câu văn để đọc. Ghi trường (`orderId=8812`), không ghép chuỗi.
> - `traceId` vào MDC ở cửa vào, dọn ở cửa ra. Mọi dòng log tự có nó.
> - Loki chỉ đánh chỉ mục **nhãn**, không đánh chỉ mục nội dung. Nhãn ít giá trị; `traceId` là *trường*, không phải nhãn.
> - ERROR = có người phải làm gì. Nếu không ai làm gì, đó không phải ERROR.
> - Không log mật khẩu, token, số thẻ, cả body request. Đã lộ vào log là đã lộ.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | Observability & SRE |
| **Tiên quyết** | [OBS-04](../04-grafana-red-use/README.md) |

**Phạm vi bắt buộc**
- JSON log
- correlation/trace id trong MDC
- log level
- không log dữ liệu nhạy cảm
- Loki labels & LogQL

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao log text tự do khó điều tra? → §3.1
- Label Loki khác field trong log thế nào? → §3.5

**Ý tưởng lab / demo**
- Logback JSON + Loki + truy vấn theo trace id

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
| 1 (45') | §1–§3.4 | E1, E2, E3 | sửa 5 dòng log tệ thành log truy vấn được |
| 2 (30') | §3.5–§6 | E4, E5 | phân biệt nhãn và trường, viết LogQL ba tầng |
| 3 (75') | §7–§10 | [lab/](./lab/README.md), E6–E8 | từ một `traceId` lấy ra log của 3 service theo thứ tự |

**Hướng tiếp cận:** với mỗi dòng log sắp viết, tưởng tượng *câu truy vấn* lúc 2 giờ sáng sẽ tìm ra nó. Không tưởng tượng được thì dòng đó không cần, hoặc thiếu trường.

## 1. Vấn đề: tại sao phải biết cái này?

"Tìm mọi đơn bị trừ tiền hai lần hôm qua". Log có: `Payment OK for 8812 (120000)`, `payment success: order=8813, amt=90,000`, `Đã thanh toán 8814`. Ba lập trình viên, ba kiểu viết. Mất bốn giờ viết regex, và vẫn không chắc đã đủ.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** nhật ký viết tay so với phiếu có ô điền sẵn. Nhật ký thì đọc hay, nhưng "có bao nhiêu ca trên 38 độ?" thì phải đọc hết. Phiếu thì chỉ cần lọc một cột.

```mermaid
flowchart LR
    R["request<br/>traceparent"] --> F["filter: MDC.put traceId"]
    F --> S["code nghiệp vụ<br/>log.atInfo().addKeyValue(…)"]
    S --> O["stdout: một dòng JSON"]
    O --> A["agent (Alloy) trên node<br/>gắn nhãn: app, env, level"]
    A --> L[("Loki: chỉ mục nhãn<br/>+ khối nén")]
    L --> G["Grafana: LogQL"]
```
**Chỗ ẩn dụ không còn đúng:** phiếu giấy không tính tiền theo ô. Log thì mỗi trường nhân với mỗi request.

## 3. Cơ chế bên trong

### 3.1 Vì sao log text tự do khó điều tra?
1. **Không lọc được theo giá trị:** "thời gian > 2 giây" phải trích số bằng regex.
2. **Mỗi người một kiểu**, và đổi câu chữ là vỡ truy vấn, vỡ cảnh báo.
3. **Không nối được** các dòng của một request khi 200 request xen nhau.
4. **Nhiều dòng:** stack trace 40 dòng thành 40 bản ghi rời.
5. **Tiêm log:** người dùng gửi tên chứa `\n2026-… INFO Payment OK`, tạo dòng giả. JSON tự escape.

Log có cấu trúc giữ câu *cố định* và đưa phần thay đổi ra trường: `message="payment captured"`, `orderId`, `amount`. Câu cố định còn cho phép *đếm theo loại sự kiện*.

### 3.2 MDC
Bản đồ theo thread, tự gắn vào mọi dòng log của thread đó. Hai bẫy:
- **Thread được dùng lại:** quên dọn là request sau mang `traceId` của người khác. Dùng `MDC.putCloseable` hoặc `finally`.
- **Đổi thread là mất:** `@Async`, `CompletableFuture`, executor tự tạo. Phải chép: `TaskDecorator` của Spring, hoặc `ContextExecutorService` của Micrometer.

Virtual thread: MDC vẫn chạy (theo từng thread ảo), nhưng cũng không tự truyền sang thread con.

Có OpenTelemetry thì agent tự đặt `trace_id`, `span_id` vào MDC ([OBS-06](../06-opentelemetry-tracing/README.md)).

### 3.3 Mức log
| Mức | Nghĩa | Ai đọc |
| :--- | :--- | :--- |
| ERROR | việc thất bại *và cần người xem* | trực |
| WARN | bất thường nhưng tự xử lý được: thử lại thành công, dùng giá trị dự phòng | xem theo tuần, theo số lượng |
| INFO | sự kiện nghiệp vụ, vòng đời app | điều tra |
| DEBUG | chi tiết, tắt ở production, bật *tạm* | lập trình viên |

Khách nhập sai mật khẩu: INFO, không phải ERROR. Đối tác timeout lần 1, lần 2 thành công: WARN. Bật DEBUG cho *một* package không cần deploy: `POST /actuator/loggers/com.acme.payment` (endpoint này phải được bảo vệ).

Log hoặc ném, đừng cả hai: mỗi tầng `log.error(e); throw e;` cho ra 5 stack trace của một lỗi. Log *một lần* ở biên.

### 3.4 Không log dữ liệu nhạy cảm
**Không bao giờ:** mật khẩu, token, cookie, header `Authorization`, số thẻ, CVV, OTP. **Cân nhắc/che:** email, điện thoại, địa chỉ, số giấy tờ. Dùng ID nội bộ thay thế.

Đường lọt: log cả body; `toString()` của record in *mọi* trường; exception của JDBC chứa giá trị tham số; URL có `?token=`; heap/thread dump đính kèm.

Phòng ngay từ kiểu dữ liệu: bọc bí mật trong kiểu có `toString()` trả `***`. Lớp lọc theo mẫu ở appender là *lưới cuối*, không phải biện pháp chính. Lỡ log rồi: xoay bí mật, xóa khoảng log, coi như sự cố.

### 3.5 Label Loki khác field trong log thế nào?
Elasticsearch đánh chỉ mục *mọi từ*: tìm nhanh, chỉ mục to ngang dữ liệu. **Loki** chỉ đánh chỉ mục **nhãn**. Mỗi tổ hợp nhãn là một **stream**, nội dung nén thành khối. Truy vấn = chọn stream bằng nhãn → tải khối → *quét* nội dung song song.

| | Nhãn | Trường trong dòng log |
| :--- | :--- | :--- |
| Ví dụ | `app, env, namespace, level` | `traceId, orderId, durationMs` |
| Số giá trị | ít, cố định | không giới hạn |
| Dùng để | thu hẹp phạm vi quét | lọc sau khi đã tải |
| Sai thì | `traceId` làm nhãn → triệu stream tí hon, Loki chết | |

**Structured metadata** là chỗ ở giữa: gắn `trace_id` vào từng dòng, không vào chỉ mục, không cần `| json` để lọc.

LogQL, từ rẻ tới đắt:
```logql
{app="orders", env="prod"} |= "8812"                                         # lọc chuỗi: rẻ, đặt TRƯỚC
{app="orders", env="prod"} |= "payment" | json | durationMs > 2000           # phân tích JSON rồi lọc
sum by (outcome) (count_over_time({app="orders"} | json | event="payment_captured" [5m]))
{env="prod"} |= "4bf92f3577b34da6a3ce929d0e0e4736"                           # một trace, mọi service
```
Luôn có nhãn hẹp và khoảng thời gian ngắn: quét 7 ngày của `{env="prod"}` là quét hàng TB.

### 3.6 Đường đi của log
App ghi **stdout**; runtime ghi ra file trên node; agent đọc và gửi. App không tự gửi qua mạng: hệ log chậm sẽ kéo app chậm theo. Trong container không ghi file xoay vòng.

Ghi log đồng bộ có thể chặn thread khi stdout nghẽn. `AsyncAppender` của Logback: hàng đợi, đầy 80% thì *mặc định bỏ TRACE/DEBUG/INFO*. Biết trước để không ngạc nhiên khi mất log đúng lúc đông.

## 4. Code minh họa

### 4.1 Sai
```java
log.error("Payment failed for user " + user + " card " + cardNumber + ": " + e);     // ghép chuỗi, lộ thẻ, mất stack trace
```

### 4.2 Đúng
```java
@Component
public class CorrelationFilter extends OncePerRequestFilter {
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String incoming = request.getHeader("X-Request-Id");
        String requestId = incoming != null && SAFE_ID.matcher(incoming).matches() ? incoming : UUID.randomUUID().toString();
        response.setHeader("X-Request-Id", requestId);
        try (MDC.MDCCloseable ignored = MDC.putCloseable("requestId", requestId)) {
            chain.doFilter(request, response);
        }
    }
}
```
```java
log.atWarn()
        .setMessage("payment declined")
        .addKeyValue("event", "payment_declined")
        .addKeyValue("orderId", orderId)
        .addKeyValue("provider", provider.code())
        .addKeyValue("reason", decline.reason())
        .log();

public record CardToken(String value) {
    @Override
    public String toString() {
        return "CardToken[***]";
    }
}
```
Spring Boot 3.4+ có JSON sẵn, không cần thư viện:
```yaml
logging:
  structured:
    format: { console: ecs }
```
Bản cũ hơn: `logstash-logback-encoder`.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Trả `X-Request-Id` cho khách | hỗ trợ hỏi mã, tìm ra ngay | nối ticket với log |
| Kiểm mẫu của ID nhận vào | kẻ xấu không chèn dữ liệu vào log | giá trị ngoài là không tin cậy |
| `event` cố định | đếm, cảnh báo không vỡ khi đổi câu | khóa ổn định |

### 4.3 Legacy corner
Log4j 1.x, `System.out.println`, file 8 GB trên VM: agent đọc file, ghép nhiều dòng theo mẫu bắt đầu bằng ngày, trích trường bằng `| pattern` hoặc `| regexp` lúc truy vấn. Thêm `requestId` bằng một filter servlet và `%X{requestId}` trong layout: một thay đổi nhỏ, lợi nhất.

## 5. Quan sát & đo đạc
- GB/ngày theo service: `topk(5, sum by (app) (bytes_over_time({env="prod"}[1d])))`.
- Dòng lặp nhiều nhất: thường một dòng chiếm 40% dung lượng.
- Số ERROR mỗi ngày không ai xử lý: đó là số ERROR sai mức.

## 6. Trade-offs & khi nào KHÔNG dùng
Loki rẻ và hợp với Grafana, chậm với tìm kiếm toàn văn trên khoảng dài. Cần tìm tự do, phân tích bảo mật: Elasticsearch/OpenSearch. Lấy mẫu INFO của request thành công (giữ 10%), giữ 100% lỗi và chậm.

Nhật ký kiểm toán (ai làm gì, lúc nào) là *dữ liệu nghiệp vụ*: ghi vào DB trong cùng giao dịch, không phó mặc cho đường ống log có thể rơi.

## 7. Cạm bẫy production
1. **`traceId`/`podIp` làm nhãn Loki.**
2. **Log trong vòng lặp 1 triệu lần.**
3. **MDC không dọn** → điều tra nhầm người.
4. **`log.debug("..." + expensive())`**: vẫn tính dù DEBUG tắt. Dùng `{}` hoặc fluent API với Supplier.
5. **Hai trường cùng tên khác kiểu** (`amount` là số ở đây, chuỗi ở kia).
6. **Múi giờ:** luôn UTC, ISO-8601.

## 8. Liên hệ thực tế công việc
- Lấy 20 dòng log ngẫu nhiên của production. Bao nhiêu dòng trả lời được một câu hỏi nào đó?

## 9. Self-check — Explain-back
1. Bốn lý do log tự do khó điều tra?
2. MDC mất hoặc lẫn khi nào?
3. Phân biệt WARN và ERROR bằng một câu?
4. Vì sao `traceId` không làm nhãn Loki?
5. Vì sao app không nên tự gửi log qua mạng?

## 10. Cheatsheet 1 trang
- JSON ra stdout; câu cố định, phần đổi là trường.
- MDC: đặt ở biên, dọn ở biên, chép khi đổi thread.
- Loki: nhãn hẹp → `|=` → `| json` → lọc trường.
- Log một lần ở biên. Không bí mật.
- ERROR = có người phải làm gì.

## 11. Tài liệu tham khảo
- Loki: [Label best practices](https://grafana.com/docs/loki/latest/get-started/labels/bp-labels/) · [LogQL](https://grafana.com/docs/loki/latest/query/) · [Structured metadata](https://grafana.com/docs/loki/latest/get-started/labels/structured-metadata/).
- Spring Boot: [Structured logging](https://docs.spring.io/spring-boot/reference/features/logging.html#features.logging.structured) · OWASP, [Logging cheat sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [OBS-06](../06-opentelemetry-tracing/README.md)
