---
id: ARCH-09
title: "Circuit Breaker, Bulkhead, Rate limiter (Resilience4j)"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-08]
related_lessons: []
related_existing: []
last_updated: 2026-12-24
---

# ARCH-09 · Circuit Breaker, Bulkhead, Rate limiter (Resilience4j)

> **TL;DR** — Khi một dependency hỏng, mục tiêu là *mất đúng tính năng đó*, không mất cả hệ thống.
> - **Bulkhead** giới hạn số thread/request đồng thời dành cho một dependency, nên nó chậm cũng không ăn hết tài nguyên chung.
> - **Circuit breaker** thấy lỗi hoặc chậm quá ngưỡng thì ngừng gọi, trả lỗi ngay, thỉnh thoảng thử lại.
> - **Rate limiter** giới hạn số lời gọi theo thời gian; bulkhead giới hạn số lời gọi *cùng lúc*. Hai thứ khác nhau.
> - **Fallback** phải là một câu trả lời đúng nghiệp vụ. Fallback sai (số dư = 0) tệ hơn báo lỗi.
> - Breaker cấu hình sai sẽ **flapping**: đóng mở liên tục vì mẫu quá ít hoặc thử lại quá ồ ạt.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |
| **Tiên quyết** | [ARCH-08](../08-timeout-retry-backoff/README.md) |

**Phạm vi bắt buộc**
- trạng thái closed/open/half-open
- sliding window
- bulkhead thread-pool vs semaphore
- fallback
- graceful degradation

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Circuit breaker cấu hình sai gây flapping thế nào? → §3.3
- Bulkhead cứu hệ thống khỏi cascading failure ra sao? → §3.4

**Ý tưởng lab / demo**
- Service phụ thuộc chậm, so sánh có/không circuit breaker + bulkhead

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
| 1 (60') | §1–§3.2 | E1, E2 | vẽ được state machine và điều kiện mỗi mũi tên |
| 2 (60') | §3.3–§3.6 | E3, E4 | tính được cỡ bulkhead từ QPS và độ trễ |
| 3 (cuối tuần) | §4–§8 | [lab/](./lab/README.md), E5–E8 | giải thích từng tham số trong một cấu hình Resilience4j |

**Hướng tiếp cận:** đi từ câu hỏi "tài nguyên nào dùng chung?". Thread, connection, bộ nhớ, CPU. Mỗi tài nguyên dùng chung là một đường lan của sự cố. Bulkhead cắt đường lan, breaker giảm thời gian đau, fallback quyết định người dùng thấy gì.

## 1. Vấn đề: tại sao phải biết cái này?

Trang sản phẩm gọi ba service: giá (10 ms), tồn kho (15 ms), gợi ý (50 ms). Chỉ giá là bắt buộc. App có 200 thread, 1.000 req/s.

Bình thường, số thread bận = `1.000 × 0,075 = 75`. Rồi service *gợi ý* chậm lên 5 giây. Số thread cần: `1.000 × 5,025 ≈ 5.000`. 200 thread cạn sau khoảng 0,2 giây. Khách không xem được giá, không đặt được hàng, vì một tính năng *trang trí*.

Đó là **cascading failure**: lỗi lan theo tài nguyên dùng chung, không theo mức quan trọng của tính năng. Điều trớ trêu: nếu service gợi ý *chết hẳn* (từ chối kết nối ngay) thì không sao cả. **Chậm nguy hiểm hơn chết.**

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** *bulkhead* là vách ngăn khoang tàu: một khoang ngập, tàu vẫn nổi. *Circuit breaker* là cầu dao điện: chập thì ngắt để không cháy nhà.

```mermaid
stateDiagram-v2
    [*] --> CLOSED
    CLOSED --> OPEN: đủ mẫu VÀ tỉ lệ lỗi/chậm ≥ ngưỡng
    OPEN --> HALF_OPEN: hết thời gian chờ
    HALF_OPEN --> CLOSED: các lời gọi thử đạt
    HALF_OPEN --> OPEN: các lời gọi thử hỏng
    note right of CLOSED: cho qua, ghi nhận kết quả
    note right of OPEN: từ chối ngay, không gọi
    note right of HALF_OPEN: chỉ cho qua vài lời gọi thử
```

**Chỗ ẩn dụ không còn đúng:** cầu dao điện đo trực tiếp dòng điện. Circuit breaker *suy đoán* từ một mẫu thống kê, nên có thể đoán sai theo cả hai hướng. Và cầu dao điện do người bật lại, còn breaker tự thử.

## 3. Cơ chế bên trong

### 3.1 Sliding window: breaker biết "hỏng" bằng cách nào?

Breaker giữ kết quả các lời gọi gần nhất trong một cửa sổ:

- **Theo số lượng** (N lời gọi cuối): mảng vòng N ô, thêm kết quả mới thì trừ kết quả cũ nhất, cập nhật tổng O(1). Nhược: lưu lượng thấp thì 100 lời gọi cuối có thể trải từ hôm qua.
- **Theo thời gian** (N giây cuối): N ô, mỗi ô gộp kết quả của một giây. Hợp khi lưu lượng dao động.

Hai loại tín hiệu:
- `failureRateThreshold`: tỉ lệ lỗi.
- `slowCallRateThreshold` + `slowCallDurationThreshold`: tỉ lệ lời gọi *chậm*. Đây là tín hiệu bắt được trường hợp ở §1; chỉ đếm lỗi thì breaker đứng nhìn, vì lời gọi 5 giây vẫn *thành công*.

`minimumNumberOfCalls` là số mẫu tối thiểu trước khi được phép kết luận.

**Lỗi nào được tính?** Chỉ tính lỗi cho thấy *dependency* có vấn đề: timeout, kết nối hỏng, 5xx. **Không** tính 400, 404, 422: đó là lỗi của người gọi. Tính nhầm thì một khách gửi dữ liệu sai liên tục sẽ ngắt breaker của tất cả mọi người.

### 3.2 Half-open: phần khó nhất

Sau `waitDurationInOpenState`, breaker cho qua một số ít lời gọi thử. Đủ kết quả thì quyết định đóng hay mở lại. Lời gọi vượt số cho phép bị từ chối. Trong Resilience4j, việc chuyển OPEN → HALF_OPEN mặc định chỉ xảy ra khi *có lời gọi tới* sau khi hết thời gian chờ; muốn tự chuyển thì bật `automaticTransitionFromOpenToHalfOpenEnabled`.

### 3.3 Cấu hình sai gây flapping thế nào?

**Flapping** là breaker mở ra đóng vào liên tục, người dùng thấy lúc được lúc không.

| Nguyên nhân | Diễn biến | Sửa |
| :--- | :--- | :--- |
| **Mẫu quá nhỏ**: `minimumNumberOfCalls = 2`, ngưỡng 50% | một lỗi ngẫu nhiên trong hai lời gọi là đủ mở | ≥ 20 mẫu |
| **Ngưỡng sát mức nền**: nền lỗi 4%, ngưỡng 5% | dao động thống kê bình thường cũng vượt | đặt xa mức nền |
| **Half-open quá dễ tính**: 1 lời gọi thử | dependency *yếu* chứ chưa chết: một lời gọi lẻ thành công → đóng → toàn bộ tải ập vào → chết → mở | thử 10–20 lời gọi; tăng tải dần |
| **Thời gian chờ quá ngắn**: 1 giây | liên tục quấy dependency đang khởi động | 10–60 giây |
| **Mọi instance cùng nhịp** | 50 instance cùng thử lại một lúc | thời gian chờ có ngẫu nhiên |

Con số cho dòng đầu: nền lỗi 5%, cửa sổ 2 lời gọi, xác suất có ít nhất một lỗi là `1 − 0,95² = 9,75%`. Cứ 10 cửa sổ thì một lần mở nhầm. Với 20 mẫu và ngưỡng 50%, cần ≥ 10 lỗi trong 20 khi nền là 5%: xác suất cỡ một phần mười triệu.

### 3.4 Bulkhead cứu hệ thống khỏi cascading failure ra sao?

Cho *gợi ý* tối đa 30 lời gọi cùng lúc. Khi nó chậm 5 giây:

```mermaid
flowchart LR
    subgraph Không bulkhead
      T1["200 thread chung"] --> X1["cả 200 chờ gợi ý"] --> D1["giá, tồn kho: không còn thread ❌"]
    end
    subgraph Có bulkhead 30
      T2["200 thread chung"] --> X2["30 chờ gợi ý"]
      T2 --> Y2["170 phục vụ giá, tồn kho ✅"]
      T2 --> Z2["request thứ 31: từ chối ngay → fallback"]
    end
```

Mất tối đa 30 thread, *bất kể* gợi ý chậm tới đâu. Đây là bảo đảm có điều kiện rất mạnh: nó không cần phát hiện gì cả, có tác dụng từ mili giây đầu tiên, trong khi breaker cần thời gian gom mẫu.

**Cỡ bulkhead** theo Little's Law: `đồng thời = QPS × độ trễ`. Gợi ý: 1.000 req/s × 50 ms = 50 lúc bình thường. Lấy theo p99 và thêm biên: nếu p99 là 100 ms → 100. Vậy con số 30 ở trên thật ra *quá nhỏ*, nó sẽ từ chối cả khi mọi thứ bình thường. Luôn tính, đừng đoán.

**Semaphore hay thread-pool?**

| | Semaphore | Thread pool riêng |
| :--- | :--- | :--- |
| Cách làm | đếm; vượt thì từ chối, chạy trên thread của người gọi | chuyển việc sang pool riêng có hàng đợi |
| Người gọi bỏ đi được khi quá giờ | **không**, phải dựa vào timeout của client | có, `future.get(timeout)` |
| Chi phí | gần 0 | chuyển ngữ cảnh, thêm thread |
| ThreadLocal (transaction, MDC, security) | còn nguyên | **mất**, phải truyền tay |
| Hợp với | client có timeout tốt, virtual thread | thư viện chặn không đặt được timeout |

Với virtual thread, thread không còn khan hiếm nên thread-pool bulkhead mất ý nghĩa, nhưng **semaphore vẫn cần**: thứ khan hiếm giờ là connection và sức chịu của dependency ([CONC-08](../../concurrency/08-virtual-threads/README.md)).

### 3.5 Rate limiter khác bulkhead

Rate limiter: tối đa 100 lời gọi *mỗi giây*. Bulkhead: tối đa 100 lời gọi *cùng lúc*. Lời gọi 10 ms với bulkhead 100 cho phép tới 10.000 lời gọi/giây; lời gọi 10 giây thì chỉ 10/giây. Dùng rate limiter khi có *hợp đồng* theo thời gian (đối tác cho 50 req/s). Dùng bulkhead để bảo vệ *tài nguyên của mình*. Thuật toán ở [SD-03](../../system-design/rate-limiter.md).

### 3.6 Fallback và graceful degradation

| Kiểu | Ví dụ | Cẩn thận |
| :--- | :--- | :--- |
| Bỏ tính năng | ẩn khối "gợi ý" | giao diện phải chịu được thiếu dữ liệu |
| Giá trị tĩnh | danh sách bán chạy chung | cập nhật định kỳ |
| Bản cũ | giá từ cache 10 phút trước | nói rõ "giá có thể thay đổi" |
| Làm sau | nhận đơn, xử lý khi hồi | phải thật sự có hàng đợi bền |
| Báo lỗi rõ | "Chưa thanh toán được, thử lại sau 1 phút" | đôi khi đây là lựa chọn *đúng nhất* |

Fallback nguy hiểm: trả `0` cho số dư, trả "không có rủi ro" khi hệ chống gian lận chết, gọi sang một dependency khác cũng đang quá tải. Fallback ít được chạy nên hay hỏng: phải test và thỉnh thoảng bật thật.

### 3.7 Thứ tự lồng nhau

Thứ tự mặc định khi dùng annotation Resilience4j với Spring Boot, từ ngoài vào trong: `Retry ( CircuitBreaker ( RateLimiter ( TimeLimiter ( Bulkhead ( gọi thật ) ) ) ) )`. Hệ quả: mỗi lần retry là một lần breaker đếm; breaker mở thì retry nhận `CallNotPermittedException`. Phải cấu hình retry **bỏ qua** exception này, nếu không nó sẽ chờ backoff rồi thử lại một thứ chắc chắn bị từ chối.

## 4. Code minh họa

### 4.1 Sai
```java
@CircuitBreaker(name = "recommend", fallbackMethod = "empty")
public List<Item> recommend(long userId) {
    return client.get(userId);          // ❌ client không timeout: breaker chỉ biết kết quả SAU khi lời gọi xong
}
List<Item> empty(long userId, Throwable t) { return List.of(); } // ❌ nuốt cả NullPointerException của chính mình
```

### 4.2 Đúng
```java
@CircuitBreaker(name = "recommend", fallbackMethod = "popularItems")
@Bulkhead(name = "recommend")
public List<Item> recommend(long userId) {
    return client.get(userId);          // client đã có timeout tổng 300 ms
}

/** Chỉ nhận lỗi của dependency; bug trong code vẫn phải nổi lên. */
List<Item> popularItems(long userId, CallNotPermittedException e) { return popular.current(); }
List<Item> popularItems(long userId, BulkheadFullException e)     { return popular.current(); }
List<Item> popularItems(long userId, ResourceAccessException e)   { return popular.current(); }
```
```yaml
resilience4j:
  circuitbreaker.instances.recommend:
    slidingWindowType: TIME_BASED
    slidingWindowSize: 10                         # 10 giây gần nhất
    minimumNumberOfCalls: 20                      # dưới 20 mẫu thì chưa kết luận
    failureRateThreshold: 50
    slowCallDurationThreshold: 250ms              # chậm hơn mức này tính là chậm
    slowCallRateThreshold: 60
    waitDurationInOpenState: 15s
    permittedNumberOfCallsInHalfOpenState: 10
    recordExceptions: [java.io.IOException, org.springframework.web.client.HttpServerErrorException, org.springframework.web.client.ResourceAccessException]
  bulkhead.instances.recommend:
    maxConcurrentCalls: 100                       # 1.000 req/s × p99 100 ms
    maxWaitDuration: 0                            # đầy thì từ chối ngay, không xếp hàng
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `maxWaitDuration: 0` | khách thấy trang ngay, thiếu khối gợi ý | xếp hàng là giữ thread, đúng thứ cần tránh |
| ngưỡng lời gọi chậm | trang chậm cũng làm khách bỏ đi | lỗi "chậm mà thành công" không lộ qua tỉ lệ lỗi |
| fallback theo từng loại lỗi | không giấu bug thật | lỗi lập trình phải thành alert |

### 4.3 Legacy corner (Java 7)
- Resilience4j cần Java 8+ (bản 2.x cần 17). Trên Java 7: Hystrix 1.5 (đã ngừng phát triển) hoặc tự viết: `Semaphore.tryAcquire()` làm bulkhead chỉ 5 dòng và cho phần lớn lợi ích.
- Trên JBoss: giới hạn theo loại request bằng `max-connections` của connector hoặc `strict-max-pool` của EJB chính là bulkhead ở mức container.
- Datasource riêng cho báo cáo (pool 5) tách khỏi giao dịch (pool 30) cũng là bulkhead, và làm được ngay hôm nay.

## 5. Quan sát & đo đạc
- Resilience4j xuất metric qua Micrometer: trạng thái breaker, tỉ lệ lỗi/chậm, số lời gọi bị từ chối, số chỗ bulkhead còn trống.
- **Alert** khi breaker mở quá N phút, không phải mỗi lần mở. Mở là nó đang làm việc.
- **Đếm chuyển trạng thái mỗi giờ:** trên vài lần là flapping.
- Đếm số lần phục vụ bằng fallback. Con số này âm thầm lên 100% trong ba tuần là chuyện có thật.
- Thử: chèn độ trễ bằng Toxiproxy ([DIST-01](../../distributed-systems/01-fallacies/README.md)), xem các API *khác* có đổi p99 không.

## 6. Trade-offs & khi nào KHÔNG dùng
| Lựa chọn | Được | Mất | Dùng khi |
| :--- | :--- | :--- | :--- |
| Chỉ timeout | đơn giản | vẫn giữ thread = QPS × timeout | lưu lượng thấp |
| Timeout + bulkhead | chặn lan, không cần phát hiện | từ chối oan nếu tính cỡ sai | mặc định cho mọi dependency |
| + circuit breaker | trả lời nhanh khi hỏng, cho dependency thở | thêm trạng thái, có thể đoán sai | dependency từ xa, lưu lượng đủ để có mẫu |
| Service mesh làm hộ | không sửa code, đồng nhất | không biết fallback nghiệp vụ | nhiều service, nhiều ngôn ngữ |

Không dùng breaker cho DB chính của app: DB chết thì không có fallback có nghĩa. Ở đó giới hạn pool và acquire timeout đã là bulkhead. Không dùng cho lời gọi 1 lần/phút: không bao giờ đủ mẫu.

## 7. Cạm bẫy production
1. **Breaker không có timeout đi kèm** — lời gọi treo thì không có kết quả để đếm → timeout trước, breaker sau.
2. **Một breaker dùng chung cho nhiều host/endpoint** — endpoint báo cáo chậm làm ngắt cả endpoint lấy giá → tách theo dependency *và* theo loại thao tác.
3. **4xx tính là lỗi** — một client gửi sai ngắt tính năng của mọi người → `ignoreExceptions`.
4. **Fallback gọi sang chỗ yếu hơn** — cache chết → fallback DB → DB chết → fallback phải rẻ hơn đường chính, hoặc có bulkhead riêng.
5. **Annotation không có tác dụng khi gọi nội bộ** — cũng là proxy như `@Transactional` ([ARCH-02](../02-bean-lifecycle-proxies/README.md)).
6. **Tổng các bulkhead lớn hơn số thread** — 5 dependency × 100 = 500 > 200 thread: hai dependency cùng chậm là vẫn cạn → tính cả tổng.

## 8. Liên hệ thực tế công việc
- Vẽ danh sách dependency của một API, đánh dấu *bắt buộc* và *có thể thiếu*. Với mỗi cái "có thể thiếu", hỏi: nếu nó chậm 30 giây thì API này có chết theo không?
- Tìm connection pool dùng chung giữa báo cáo nặng và giao dịch.

## 9. Self-check — Explain-back
1. Vì sao dependency chậm nguy hiểm hơn dependency chết hẳn?
2. Vẽ ba trạng thái và điều kiện chuyển. Half-open để làm gì?
3. Kể ba cấu hình gây flapping và cách sửa.
4. 800 req/s, p99 là 120 ms: bulkhead bao nhiêu? Vì sao bulkhead có tác dụng sớm hơn breaker?
5. Cho một fallback tốt và một fallback nguy hiểm. Khác nhau ở đâu?

## 10. Cheatsheet 1 trang
- Timeout → bulkhead → breaker → fallback, theo thứ tự nên thêm.
- Bulkhead = QPS × p99 + biên; đầy thì từ chối ngay.
- Breaker: ≥ 20 mẫu, tính cả lời gọi chậm, chờ 10–60 s, thử 10+ lời gọi, bỏ qua 4xx.
- Retry ngoài breaker; retry bỏ qua `CallNotPermittedException`.
- Fallback: rẻ hơn, đúng nghiệp vụ, được test, được đếm.

## 11. Tài liệu tham khảo
- [Resilience4j — CircuitBreaker](https://resilience4j.readme.io/docs/circuitbreaker), [Bulkhead](https://resilience4j.readme.io/docs/bulkhead), [Spring Boot (thứ tự aspect)](https://resilience4j.readme.io/docs/getting-started-3).
- Martin Fowler — [CircuitBreaker](https://martinfowler.com/bliki/CircuitBreaker.html).
- Michael Nygard — *Release It!* (2nd ed.): Circuit Breaker, Bulkheads, Cascading Failures, Slow Responses.
- Google SRE Book — [Addressing Cascading Failures](https://sre.google/sre-book/addressing-cascading-failures/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
