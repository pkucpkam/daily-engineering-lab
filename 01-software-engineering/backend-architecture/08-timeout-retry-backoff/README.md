---
id: ARCH-08
title: "Timeout, Retry, Backoff & Jitter"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-07]
related_lessons: []
related_existing: []
last_updated: 2026-12-24
---

# ARCH-08 · Timeout, Retry, Backoff & Jitter

> **TL;DR** — Mọi lời gọi mạng phải có timeout. Retry là *thêm tải* vào lúc hệ thống yếu nhất, nên phải có điều kiện.
> - **Timeout:** connect, read và **tổng thời gian** là ba thứ khác nhau. Thiếu cái cuối thì vẫn có thể treo rất lâu.
> - **Chỉ retry** khi lỗi tạm thời *và* thao tác idempotent.
> - **Backoff** giãn các lần thử ra; **jitter** ngăn các client thử cùng lúc. Thiếu jitter thì backoff chỉ dời cơn sóng đi chỗ khác.
> - **Retry nhiều tầng nhân với nhau:** 3 tầng, mỗi tầng 3 lần gọi → tầng dưới nhận **27** lần. Chỉ retry ở một tầng.
> - **Retry budget** (ví dụ tối đa 10% số request) là thứ ngăn retry biến sự cố nhỏ thành sập.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |
| **Tiên quyết** | [ARCH-07](../07-cache-stampede-hot-key/README.md) |

**Phạm vi bắt buộc**
- timeout mọi lời gọi mạng
- retry chỉ cho lỗi tạm thời và thao tác idempotent
- exponential backoff
- full jitter
- retry budget
- retry storm

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Retry không jitter đánh sập downstream như thế nào? → §3.4
- Retry ở nhiều tầng nhân lên bao nhiêu lần? → §3.5

**Ý tưởng lab / demo**
- Mô phỏng retry storm 3 tầng và sửa bằng retry budget + jitter

**Tài liệu gốc gợi ý**
- Spring Framework Reference
- Release It!
- Microsoft REST API Guidelines
- Resilience4j docs

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1, E2 | kể được các chỗ một lời gọi HTTP có thể treo |
| 2 (60') | §3.3–§3.6 | E3, E4 | vẽ được đồ thị sóng retry có và không có jitter |
| 3 (cuối tuần) | §4–§8 | [lab/](./lab/README.md), E5–E8 | review được một đoạn cấu hình retry và chỉ ra lỗi |

**Hướng tiếp cận:** trước mỗi lời gọi ra ngoài, trả lời theo thứ tự: chờ tối đa bao lâu? Lỗi nào đáng thử lại? Thử lại có gây hậu quả hai lần không? Ai *khác* trong chuỗi cũng đang retry? Khi nào thì bỏ cuộc?

## 1. Vấn đề: tại sao phải biết cái này?

Ba câu chuyện ngắn:

1. Đối tác vận chuyển chậm lại, mỗi lời gọi mất 60 giây. App có 200 thread, 50 req/s cần gọi đối tác. Sau **4 giây**, cả 200 thread đều đang chờ. API không liên quan gì tới vận chuyển cũng chết.
2. Service thanh toán nghẽn 30 giây. Ba tầng phía trên mỗi tầng retry 3 lần. Thanh toán hồi phục nhưng nhận tải gấp nhiều lần bình thường và chết tiếp.
3. Client timeout sau 5 giây rồi gửi lại lệnh chuyển tiền. Lệnh đầu thật ra đã thành công ở giây thứ 6. Khách bị trừ hai lần.

Câu 1 thiếu timeout. Câu 2 thừa retry. Câu 3 retry thao tác không idempotent.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: gọi tổng đài đang quá tải.** Mọi người bấm gọi lại ngay thì tổng đài càng nghẽn. Mọi người đều nghe "vui lòng gọi lại sau 60 giây" thì đúng giây thứ 60 tổng đài lại nghẽn. Mỗi người chờ một khoảng *ngẫu nhiên* thì tổng đài phục vụ dần được hết.

```mermaid
flowchart TB
    C[Gọi ra ngoài] --> T{"Xong trước<br/>timeout?"}
    T -->|có, thành công| OK[Trả kết quả]
    T -->|lỗi / hết giờ| R{"Lỗi tạm thời?"}
    R -->|không: 400, 401, 404, 422| F[Báo lỗi ngay]
    R -->|có: 503, 429, reset, timeout| I{"Idempotent?"}
    I -->|không| F
    I -->|có| B{"Còn deadline<br/>và còn budget?"}
    B -->|không| F
    B -->|có| W["Chờ backoff + jitter"] --> C
```

**Chỗ ẩn dụ không còn đúng:** người gọi tổng đài biết chắc là chưa nói chuyện được. Chương trình gặp timeout thì **không biết** yêu cầu đã được thực hiện hay chưa. Đó là lý do cần idempotency.

## 3. Cơ chế bên trong

### 3.1 Một lời gọi HTTP có thể kẹt ở đâu?

| Giai đoạn | Timeout tương ứng | Bỏ quên thì |
| :--- | :--- | :--- |
| Chờ lấy connection từ pool | acquire / connection request timeout | thread chờ pool vô hạn |
| Phân giải DNS | thường không có tùy chọn riêng | treo theo cấu hình hệ điều hành |
| TCP connect | connect timeout | máy chết không trả RST: chờ OS thử lại SYN, có thể tới vài phút |
| TLS handshake | tùy client gộp vào đâu | |
| Chờ byte đầu tiên, giữa hai lần nhận | read (socket) timeout | server nhận request rồi im lặng |
| **Tổng** | call / request timeout | xem dưới |

**Read timeout không giới hạn tổng thời gian.** Nó là khoảng im lặng tối đa giữa hai lần nhận dữ liệu. Server nhỏ giọt 1 byte mỗi 4 giây với read timeout 5 giây sẽ không bao giờ bị ngắt. Vì vậy cần timeout tổng. `HttpClient` của JDK có `HttpRequest.timeout(...)`, tính tới khi nhận được *response headers*, không bao gồm việc đọc hết body; muốn giới hạn cả body thì bọc thêm `CompletableFuture.orTimeout`.

**Mặc định của các client thường là chờ vô hạn hoặc rất lâu.** `HttpURLConnection` mặc định 0, nghĩa là vô hạn. JDBC driver PostgreSQL: `socketTimeout` mặc định 0. Đừng tin mặc định, hãy đặt tường minh.

### 3.2 Đặt timeout bao nhiêu?

Lấy phân phối độ trễ thật của lời gọi, chọn quanh **p99,9 cộng biên**. Đặt ngay ở p99 nghĩa là chủ động làm hỏng 1% request vốn sẽ thành công. Đặt gấp 100 lần p99 thì không bảo vệ được gì.

Kiểm tra ngược bằng Little's Law ([PERF-03](../../performance/03-littles-law-queueing/README.md)): số thread bị giữ khi đối tác treo = `req/s × timeout`. Với 50 req/s và timeout 2 giây là 100 thread. Bạn có 200 thread: còn sống, nhưng mất một nửa. Nếu không chấp nhận được thì cần bulkhead ([ARCH-09](../09-circuit-breaker-bulkhead/README.md)).

**Deadline propagation.** Client chờ 3 giây. Service A dùng hết 2,5 giây rồi gọi B với timeout 2 giây: B làm việc cho một người đã bỏ đi. Cách đúng là truyền *thời hạn còn lại* qua các tầng (gRPC có sẵn; HTTP thì tự đặt header) và bỏ cuộc sớm khi không còn đủ thời gian.

Nguyên tắc suy ra: **timeout tầng ngoài phải lớn hơn tổng các lần thử của tầng trong**. Tầng trong 3 lần × 1 giây + backoff ≈ 3,5 giây mà tầng ngoài chỉ chờ 2 giây thì hai lần retry cuối vô ích.

### 3.3 Lỗi nào được retry?

| Tình huống | Retry? | Vì sao |
| :--- | :--- | :--- |
| Connection refused, connect timeout | có, kể cả POST | request chắc chắn chưa tới server |
| 503, 429 | có, theo `Retry-After` | server nói rõ là tạm thời |
| 502, 504, read timeout, connection reset giữa chừng | **chỉ khi idempotent** | không biết server đã làm chưa |
| 500 | thận trọng, ít lần | có thể là bug, thử lại vẫn lỗi |
| 400, 401, 403, 404, 422 | không | gửi lại y hệt thì kết quả y hệt |

`GET`, `PUT`, `DELETE` idempotent theo định nghĩa HTTP; `POST` thì không, trừ khi có `Idempotency-Key` ([ARCH-04](../04-rest-api-design/README.md)). Cẩn thận: nhiều thư viện tự retry ngầm một số lỗi kết nối. Đọc tài liệu client bạn dùng.

### 3.4 Retry không jitter đánh sập downstream như thế nào?

Lúc `t = 0`, service B khựng 1 giây và 1.000 request lỗi cùng lúc.

- **Retry ngay:** 1.000 request quay lại ngay lập tức, cộng với tải mới.
- **Backoff mũ, không jitter** (1s, 2s, 4s): 1.000 client đã *đồng bộ* với nhau bởi cùng một sự cố. Chúng quay lại đúng `t = 1`, rồi `t = 3`, rồi `t = 7`. Mỗi lần là một cú đập 1.000 request trong vài mili giây, xen giữa là khoảng trống B ngồi chơi.
- **Full jitter:** mỗi client chờ `random(0, min(cap, base × 2^n))`. 1.000 request trải đều trong 1 giây.

```text
Không jitter:   t=1.000s ████████████████████ 1000
Full jitter:    t=0–1s   ██ ██ ██ ██ ██ ██    ~100 mỗi 100 ms
```

| Công thức | Khoảng chờ lần n | Nhận xét |
| :--- | :--- | :--- |
| Full jitter | `rand(0, B)`, `B = min(cap, base·2^n)` | rải tốt nhất, đôi khi chờ gần 0 |
| Equal jitter | `B/2 + rand(0, B/2)` | luôn chờ ít nhất một nửa |
| Decorrelated | `min(cap, rand(base, prev·3))` | dựa trên lần chờ trước |

Mô phỏng của AWS cho thấy full jitter giảm mạnh tổng số lời gọi và thời gian hoàn thành so với không jitter. Chọn full jitter làm mặc định.

Jitter không chỉ cho retry. Mọi việc định kỳ trên nhiều máy đều cần: cron, làm mới token, heartbeat, TTL cache.

### 3.5 Retry ở nhiều tầng nhân lên bao nhiêu lần?

```mermaid
flowchart LR
    U[Client] -->|1| G["Gateway<br/>3 lần gọi"]
    G -->|3| A["Service A<br/>3 lần gọi"]
    A -->|9| B["Service B<br/>3 lần gọi"]
    B -->|27| D[(DB đang nghẽn)]
```

Mỗi tầng gọi tối đa `r` lần thì tầng cuối nhận `r^số tầng`: 3³ = **27 lần** tải bình thường, đúng vào lúc nó yếu nhất. Phân biệt "3 lần gọi" (1 gốc + 2 retry) với "3 retry" (4 lần gọi): trường hợp sau là 4³ = 64.

**Quy tắc: retry ở đúng một tầng.** Thường là tầng gần nơi lỗi nhất *mà biết thao tác có idempotent hay không*. Các tầng khác thấy lỗi thì truyền lên.

### 3.6 Retry budget

Backoff và jitter giới hạn *tốc độ mỗi client*. Khi có rất nhiều client, tổng tải vẫn tăng. Budget giới hạn **tỉ lệ**: retry không vượt quá 10% số request gốc.

Cài đặt bằng token bucket: mỗi request gốc nạp 0,1 token, mỗi retry tiêu 1 token, xô có trần. Bình thường xô đầy, lỗi lẻ tẻ được retry thoải mái. Khi downstream hỏng hẳn, xô cạn rất nhanh và hệ thống *tự ngừng retry*. Tải tối đa lên downstream là 1,1 lần thay vì 3 lần.

So với circuit breaker: budget chỉ tắt *retry*, request gốc vẫn đi qua; breaker chặn *mọi* request.

## 4. Code minh họa

### 4.1 Sai
```java
for (int i = 0; i < 5; i++) {
    try { return http.send(request, BodyHandlers.ofString()); }  // ❌ không timeout
    catch (Exception e) { Thread.sleep(1000); }                  // ❌ mọi lỗi, chờ cố định, nuốt lỗi
}
return null;                                                     // ❌ người gọi nhận NPE ở chỗ khác
```

### 4.2 Đúng
```java
public <T> T call(Callable<T> action, Predicate<Exception> retryable, Instant deadline) throws Exception {
    for (int attempt = 0; ; attempt++) {
        try {
            T result = action.call();
            budget.onSuccess();
            return result;
        } catch (Exception e) {
            long capMillis = Math.min(MAX_DELAY_MILLIS, BASE_DELAY_MILLIS << attempt);
            long delay = ThreadLocalRandom.current().nextLong(capMillis + 1);        // full jitter
            boolean outOfTime = Instant.now().plusMillis(delay).isAfter(deadline);
            if (attempt + 1 >= MAX_ATTEMPTS || !retryable.test(e) || outOfTime || !budget.tryAcquire()) {
                throw e;                                                             // giữ nguyên lỗi gốc
            }
            Thread.sleep(delay);
        }
    }
}
```
| Điều kiện dừng | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `!retryable` | không trừ tiền hai lần; báo lỗi nhập liệu ngay | gửi lại cùng request vô nghĩa |
| `outOfTime` | khách đã bỏ đi thì đừng làm nữa | không giữ thread cho kết quả không ai nhận |
| `budget` | thà vài người thấy lỗi còn hơn tất cả | chặn khuếch đại tải |

Thứ tự trong điều kiện có ý nghĩa: `budget.tryAcquire()` đứng cuối để không tiêu token khi đằng nào cũng dừng.

### 4.3 Resilience4j
```java
RetryConfig config = RetryConfig.custom()
        .maxAttempts(3)                                   // TỔNG số lần gọi, gồm lần đầu
        .intervalFunction(IntervalFunction.ofExponentialRandomBackoff(200, 2.0, 0.5))
        .retryOnException(e -> e instanceof ConnectException || e instanceof HttpTimeoutException)
        .build();
```
Lưu ý: `ofExponentialRandomBackoff` với hệ số 0,5 cho khoảng chờ ±50% quanh giá trị mũ, không phải full jitter.

### 4.4 Legacy corner (Java 7 / JBoss)
- `HttpURLConnection`: luôn gọi `setConnectTimeout` và `setReadTimeout`. Không có timeout tổng: chạy trong `ExecutorService` rồi `future.get(3, SECONDS)`, nhớ `cancel(true)`, và biết rằng interrupt không ngắt được socket đang đọc.
- JDBC: `Statement.setQueryTimeout` cho câu lệnh, `socketTimeout` của driver cho mạng chết. Cần cả hai.
- EJB: transaction JTA mặc định 300 giây trên JBoss. Lời gọi HTTP trong transaction giữ connection DB suốt thời gian đó ([ARCH-03](../03-transactional-pitfalls/README.md)).
- Java 7 có `ThreadLocalRandom`, nên jitter viết được ngay.

## 5. Quan sát & đo đạc
| Metric | Câu hỏi nó trả lời |
| :--- | :--- |
| số lần gọi *theo thứ tự lần thử* (attempt=1,2,3) | retry đang chiếm bao nhiêu phần tải? |
| tỉ lệ thành công của lần thử 2 trở đi | retry có ích không? Gần 0% thì tắt đi |
| số lần bỏ cuộc theo lý do (timeout, budget, hết lượt) | giới hạn nào đang chạm? |
| độ trễ phía client và phía server của cùng lời gọi | chênh lớn = chờ ở pool hoặc mạng |

Dấu hiệu retry storm trên dashboard: tải vào service B tăng gấp nhiều lần **trong khi tải từ người dùng không đổi**.

Thử timeout bằng tay: `nc -l 9999` mở một cổng nhận kết nối mà không bao giờ trả lời. Trỏ client của bạn vào đó và bấm giờ.

## 6. Trade-offs & khi nào KHÔNG dùng
| Lựa chọn | Được | Mất | Dùng khi |
| :--- | :--- | :--- | :--- |
| Không retry | đơn giản, không khuếch đại | người dùng thấy lỗi thoáng qua | thao tác không idempotent; tầng giữa |
| Retry đồng bộ | che lỗi ngắn | tăng độ trễ, giữ thread | lỗi hồi trong < 1 giây |
| Đẩy vào hàng đợi, thử lại sau | chịu được mất kết nối hàng giờ | kết quả bất đồng bộ | email, webhook, đồng bộ đối tác |
| Hedged request (gửi bản thứ hai khi quá p95) | cắt đuôi độ trễ | thêm khoảng 5% tải | đọc idempotent, có nhiều replica |

## 7. Cạm bẫy production
1. **Timeout của client ngắn hơn của server** — client bỏ đi và gửi lại, server vẫn làm bản cũ, tải nhân đôi → timeout giảm dần từ ngoài vào trong.
2. **Retry timeout trên POST không có idempotency key** — trừ tiền hai lần → thêm key hoặc không retry.
3. **Retry bên trong `@Transactional`** — giữ connection DB suốt thời gian chờ → gọi ra ngoài transaction.
4. **Hai lớp cùng retry mà không biết** — thư viện HTTP, SDK, service mesh, code của bạn → liệt kê và giữ một.
5. **Bỏ qua `Retry-After`** — bị đối tác chặn hẳn → tôn trọng header.
6. **Nuốt lỗi giữa các lần thử** — log chỉ có "failed after 3 attempts" → giữ nguyên nhân gốc, log mỗi lần thử ở mức thấp.

## 8. Liên hệ thực tế công việc
- Lập bảng mọi lời gọi ra ngoài trong một service: connect timeout, read timeout, timeout tổng, retry. Ô nào trống là rủi ro.
- Tìm `Thread.sleep` trong vòng lặp có `try/catch`. Đó là retry viết tay.
- Vẽ chuỗi gọi dài nhất và ghi số lần thử ở mỗi tầng. Nhân lại.

## 9. Self-check — Explain-back
1. Kể các loại timeout trong một lời gọi HTTP. Vì sao có read timeout 5 giây mà lời gọi vẫn kéo dài 10 phút?
2. Vì sao backoff mũ không có jitter vẫn đánh sập được downstream?
3. Bốn tầng, mỗi tầng tối đa 3 lần gọi: tầng cuối nhận mấy lần? Sửa thế nào?
4. Lỗi nào retry được cả với POST? Lỗi nào chỉ retry khi idempotent? Vì sao khác nhau?
5. Retry budget khác số lần thử tối đa ở điểm nào?

## 10. Cheatsheet 1 trang
- Đặt đủ: pool acquire, connect, read, **tổng**. Chọn quanh p99,9 + biên.
- Thread bị giữ = req/s × timeout.
- Retry khi: tạm thời ∧ idempotent ∧ còn deadline ∧ còn budget.
- `delay = rand(0, min(cap, base·2^n))`.
- Khuếch đại = (số lần gọi)^(số tầng) → chỉ retry ở một tầng.
- Budget 10% → tải tối đa 1,1×.

## 11. Tài liệu tham khảo
- AWS Builders' Library — [Timeouts, retries, and backoff with jitter](https://aws.amazon.com/builders-library/timeouts-retries-and-backoff-with-jitter/).
- AWS Architecture Blog — [Exponential Backoff And Jitter](https://aws.amazon.com/blogs/architecture/exponential-backoff-and-jitter/): so sánh các kiểu jitter.
- Google SRE Book — [Addressing Cascading Failures](https://sre.google/sre-book/addressing-cascading-failures/) và [Handling Overload](https://sre.google/sre-book/handling-overload/): retry budget, khuếch đại nhiều tầng.
- [Resilience4j — Retry](https://resilience4j.readme.io/docs/retry).
- Michael Nygard — *Release It!* (2nd ed.): Timeouts, Fail Fast.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
