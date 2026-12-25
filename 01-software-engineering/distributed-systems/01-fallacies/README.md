---
id: DIST-01
title: "8 Fallacies of Distributed Computing"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: []
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# DIST-01 · 8 Fallacies of Distributed Computing

> **TL;DR** — Khi hai phần của hệ thống nói chuyện qua mạng, có tám điều ta vô thức tin là đúng và đều sai: mạng tin cậy, độ trễ bằng 0, băng thông vô hạn, mạng an toàn, topology không đổi, có một quản trị viên, chuyển dữ liệu miễn phí, mạng đồng nhất.
> - Khác biệt gốc rễ với chương trình một máy là **partial failure**: một phần hỏng, phần kia không biết.
> - Sau một timeout có **ba** khả năng: request chưa tới, đang xử lý, đã xong nhưng trả lời bị mất. Bạn không phân biệt được.
> - Cách sống chung: timeout, idempotency, và luôn có cách *hỏi lại* trạng thái.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |

**Phạm vi bắt buộc**
- từng fallacy với sự cố thực tế
- partial failure
- network partition

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Partial failure khác lỗi trong 1 process thế nào? → §3.1
- Fallacy nào gây nhiều sự cố nhất trong hệ thống bạn từng làm? → §3.4

**Ý tưởng lab / demo**
- Dùng Toxiproxy tiêm latency/packet loss vào lời gọi giữa 2 service

**Tài liệu gốc gợi ý**
- Designing Data-Intensive Applications
- Kafka: The Definitive Guide
- Raft paper (raft.github.io)
- Jepsen analyses
- microservices.io

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2–3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1, E2 | kể được ba khả năng sau một timeout, và vì sao không phân biệt được |
| 2 (60') | §3.3–§4 | E3, E4 | với mỗi fallacy, nêu một dòng code đang tin vào nó |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | tự tiêm được độ trễ và mất kết nối vào hệ thống của mình |

**Hướng tiếp cận:** đây là bài mở đầu cho cả nhóm DIST. Đừng học thuộc tám câu. Với mỗi câu, tìm *một chỗ trong code bạn từng viết* đã tin vào nó. Nếu không tìm được, rất có thể bạn chưa nhìn kỹ.

## 1. Vấn đề: tại sao phải biết cái này?

```java
order.setStatus(PAID);
paymentClient.charge(order);     // trước đây: gọi hàm. Bây giờ: gọi mạng.
```
Hai dòng trông y như cũ sau khi tách service. Nhưng lời gọi thứ hai giờ có thể: chờ 30 giây; ném lỗi *dù tiền đã trừ*; chạy hai lần; trả lời bằng phiên bản dữ liệu của 5 phút trước. IDE không gạch đỏ gì cả.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** gọi hàm là nói chuyện trong cùng phòng. Gọi mạng là **gửi thư**. Không thấy hồi âm, bạn không biết: thư lạc, người ta chưa đọc, hay hồi âm bị lạc.

```mermaid
sequenceDiagram
    participant A as Client
    participant B as Server
    A-xB: (1) request bị mất
    Note over B: không có gì xảy ra
    A->>B: (2) request tới
    Note over B: đang xử lý, rất chậm
    A->>B: (3) request tới
    Note over B: đã trừ tiền ✅
    B--xA: trả lời bị mất
    Note over A: cả ba trường hợp: "timeout"
```
**Chỗ ẩn dụ không còn đúng:** bưu điện không gửi thư của bạn hai lần. Mạng cộng với retry thì có.

## 3. Cơ chế bên trong

### 3.1 Partial failure khác lỗi trong 1 process thế nào?

| | Một process | Hai process qua mạng |
| :--- | :--- | :--- |
| Hỏng kiểu nào | tất cả cùng chết | một nửa chết, nửa kia chạy tiếp |
| Biết kết quả? | return hoặc exception: chắc chắn | có trạng thái thứ ba: **không biết** |
| Bộ nhớ chung | có | không; mỗi bên một bản hiểu biết riêng |
| Đồng hồ chung | có | không ([DIST-07](../07-time-clocks-ordering/README.md)) |
| Dọn dẹp | `finally`, rollback | phía kia có thể không nghe được lệnh dọn |

Trong một process, lập trình viên viết cho hai kết cục. Trong hệ phân tán, luôn là ba. Quên kết cục thứ ba là nguồn của phần lớn lỗi dữ liệu.

### 3.2 Vì sao không thể phân biệt "chậm" với "chết"?
Trong mạng *bất đồng bộ* (không có giới hạn trên cho thời gian truyền), im lặng không mang thông tin. Mọi cơ chế phát hiện lỗi đều là **đoán bằng timeout**:
- Ngắn: tố oan node đang GC → failover không cần thiết, có thể thành hai leader.
- Dài: phát hiện chậm, người dùng chờ.

Kubernetes, Kafka, Redis Sentinel, PostgreSQL HA đều dựa vào sự đánh đổi này. Không có giá trị đúng, chỉ có giá trị hợp với cái giá của mỗi loại sai.

### 3.3 Tám fallacy
| # | Ta tin rằng | Thực tế | Dấu hiệu trong code | Đối phó |
| :---: | :--- | :--- | :--- | :--- |
| 1 | Mạng tin cậy | gói mất, kết nối đứt, switch hỏng | gọi HTTP không xử lý lỗi | timeout, retry, idempotency |
| 2 | Độ trễ = 0 | cùng AZ ~0,5 ms; khác châu lục ~150–250 ms | gọi API trong vòng lặp (N+1 qua mạng) | gọi theo lô, song song, cache |
| 3 | Băng thông vô hạn | link đầy, trả tiền theo GB | trả cả object 2 MB để lấy một trường | phân trang, chọn trường, nén |
| 4 | Mạng an toàn | nghe lén, giả mạo, cả trong mạng nội bộ | HTTP thường giữa các service, tin header | TLS, xác thực service |
| 5 | Topology không đổi | pod, IP, node thay liên tục | IP ghi cứng, cache DNS vĩnh viễn | service discovery, TTL ngắn |
| 6 | Có một quản trị viên | đội khác, công ty khác, cloud khác | thay đổi API không báo ai | versioning, hợp đồng, runbook chung |
| 7 | Chuyển dữ liệu miễn phí | serialize tốn CPU; cloud tính tiền liên AZ, ra internet | service "nói nhiều" | gom lời gọi, đặt cạnh nhau |
| 8 | Mạng đồng nhất | MTU khác, proxy cắt kết nối rảnh, giao thức khác | tin keep-alive sống mãi | cấu hình idle timeout khớp nhau |

Tính cho #2: màn hình gọi 40 lần tuần tự, mỗi lần 2 ms ở máy dev thành 80 ms. Đưa service sang vùng khác, 30 ms mỗi lần → 1,2 giây. Code không đổi một chữ.

### 3.4 Fallacy nào gây nhiều sự cố nhất?
Câu trả lời của bạn phải đến từ hệ thống của bạn. Để có căn cứ, lấy 10 sự cố gần nhất và gắn nhãn. Khuynh hướng thường gặp:
- **#1 và #2** gây nhiều nhất về *số lượng*: thiếu timeout, N+1 qua mạng.
- **#5** gây nhiều *bất ngờ* khi lên Kubernetes: DNS cache, connection tới pod đã chết.
- **#8** khó tìm nhất: load balancer cắt kết nối rảnh sau 60 giây trong khi pool giữ 10 phút; lời gọi đầu tiên sau giờ nghỉ trưa luôn lỗi.

### 3.5 Network partition
Partition: hai nhóm node đều sống, không nói chuyện được với nhau. Nguyên nhân thường không phải đứt cáp mà là: cấu hình firewall sai, card mạng lỗi một chiều, GC pause dài (về mặt quan sát thì *giống hệt* partition). Hệ thống phải chọn: ngừng phục vụ một phía, hoặc phục vụ cả hai và chấp nhận lệch nhau. Đó là [CAP](../02-cap-pacelc/README.md).

Partition **không đối xứng** còn khó chịu hơn: A nghe được B, B không nghe được A.

## 4. Code minh họa

### 4.1 Tin vào mạng
```java
for (long id : productIds) {                       // #2: 100 lời gọi tuần tự
    Price price = restTemplate.getForObject(       // #1: không timeout, không xử lý "không biết"
            "http://10.0.3.17:8080/prices/" + id,  // #5: IP cứng; #4: HTTP trần
            Price.class);
    total += price.amount();
}
```

### 4.2 Biết mình đang gửi thư
```java
Map<Long, Price> prices = priceClient.findAll(productIds);     // một lời gọi theo lô, có timeout tổng

PaymentResult charge(Order order) {
    String key = "order-" + order.id();                        // khóa sinh từ nghiệp vụ, không đổi khi thử lại
    try {
        return psp.charge(order.amount(), key);
    } catch (TimeoutException unknown) {                       // trạng thái thứ ba
        payments.markUnknown(order.id());                      // KHÔNG ghi là thất bại
        return PaymentResult.pending();                        // job đối soát sẽ hỏi lại PSP bằng key
    }
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Trạng thái `UNKNOWN` riêng | không báo khách "thất bại" khi tiền đã trừ | timeout không nói gì về phía server |
| Khóa từ mã đơn | thử lại không trừ hai lần | server khử trùng được |
| Lời gọi theo lô | trang vẫn nhanh khi service dời đi | số vòng mạng không phụ thuộc số sản phẩm |

### 4.3 Legacy corner
EJB remote, RMI, CORBA sinh ra từ ý tưởng "gọi từ xa giống gọi tại chỗ", và là bài học lịch sử vì sao ý tưởng đó thất bại. Bài viết *A Note on Distributed Computing* (1994) phân tích đúng điều này. Trên JBoss: kiểm tra mọi remote EJB có `invocation.timeout`; JDBC có `socketTimeout`; datasource có validation để không dùng kết nối đã bị firewall cắt.

## 5. Quan sát & đo đạc
- Vẽ *bản đồ lời gọi* của một request: bao nhiêu lần qua mạng, tuần tự hay song song. Tracing làm việc này tự động ([OBS-06](../../../02-devops-and-cloud/observability-sre/06-opentelemetry-tracing/README.md)).
- Tiêm lỗi: Toxiproxy (`latency`, `timeout`, `bandwidth`, `reset_peer`), hoặc `tc qdisc add dev eth0 root netem delay 100ms loss 5%`.
- Đo tỉ lệ kết quả "không biết", tách khỏi tỉ lệ lỗi.

## 6. Trade-offs & khi nào KHÔNG dùng
Cách đối phó tốt nhất với fallacy là **ít lời gọi mạng hơn**. Mỗi ranh giới mạng thêm vào phải có lý do ([ARCH-11](../../backend-architecture/11-modular-monolith-vs-microservices/README.md)). Mặt khác, đừng bọc mọi lời gọi nội bộ ít quan trọng bằng đủ bộ breaker, saga: chi phí phức tạp cũng là thật.

## 7. Cạm bẫy production
1. **Coi timeout là thất bại** → trừ tiền hai lần, hoặc hủy đơn đã trả tiền.
2. **Idle timeout lệch nhau** — LB cắt trước pool → pool `maxIdle`/`maxLifetime` ngắn hơn LB.
3. **DNS cache của JVM** — hai giá trị `networkaddress.cache.ttl` và client pool đều giữ địa chỉ cũ.
4. **Test chỉ có mạng hoàn hảo** — localhost che cả tám fallacy → tiêm lỗi trong CI cho luồng tiền.
5. **Dữ liệu qua AZ** — hóa đơn cloud tăng vì replica đọc ở AZ khác.

## 8. Liên hệ thực tế công việc
- Lấy một API quan trọng, đếm lời gọi mạng. Nhân với 30 ms. Con số đó có chấp nhận được không nếu một service dời vùng?
- Tìm một `catch` cho lỗi mạng đang ghi `FAILED`.

## 9. Self-check — Explain-back
1. Ba khả năng sau một timeout là gì? Vì sao client không phân biệt được?
2. Partial failure khác crash ở đâu?
3. Chọn ba fallacy, mỗi cái nêu một dấu hiệu trong code.
4. Vì sao không tồn tại timeout "đúng" để phát hiện node chết?
5. GC pause 20 giây giống network partition ở điểm nào?

## 10. Cheatsheet 1 trang
- Kết quả của lời gọi mạng: thành công / thất bại / **không biết**.
- Ghi → idempotency key + trạng thái UNKNOWN + đối soát.
- Đọc → theo lô, song song, timeout tổng.
- Cùng AZ ~0,5 ms · khác AZ ~1–2 ms · khác châu lục ~150+ ms.
- Test với Toxiproxy trước khi production test giúp bạn.

## 11. Tài liệu tham khảo
- Peter Deutsch và cộng sự — [Fallacies of distributed computing](https://en.wikipedia.org/wiki/Fallacies_of_distributed_computing).
- Waldo et al. — *A Note on Distributed Computing* (1994).
- DDIA, chương 8 — The Trouble with Distributed Systems.
- Bailis & Kingsbury — [The Network is Reliable](https://queue.acm.org/detail.cfm?id=2655736).
- [Toxiproxy](https://github.com/Shopify/toxiproxy).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
