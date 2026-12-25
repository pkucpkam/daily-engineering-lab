---
id: OBS-11
title: "Chaos engineering & game day"
domain: 02-devops-and-cloud/observability-sre
phase: Y2Q4
kind: lesson
status: draft
prerequisites: [OBS-10]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# OBS-11 · Chaos engineering & game day

> **TL;DR** — Chaos engineering là *thí nghiệm*: có giả thuyết, có số đo, có nút dừng. Không có ba thứ đó thì chỉ là gây sự cố.
> - Bắt đầu bằng câu "chúng tôi tin rằng khi X hỏng, khách vẫn Y".
> - **Blast radius** nhỏ nhất vẫn dạy được điều gì: dev → staging → 1% production.
> - Tiêm *chậm* đáng giá hơn tiêm *chết*: hệ thống thường chịu được chết, không chịu được chậm.
> - Nếu bạn đã biết nó sẽ hỏng: đừng làm thí nghiệm, đi sửa trước.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | Observability & SRE |
| **Tiên quyết** | [OBS-10](../10-incident-management/README.md) |

**Phạm vi bắt buộc**
- giả thuyết steady state
- blast radius
- công cụ (Chaos Mesh, Toxiproxy, kill pod)
- game day

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Chaos engineering khác "phá cho vui" ở đâu? → §3.1
- Bắt đầu chaos khi hệ thống chưa có SLO được không? → §3.3

**Ý tưởng lab / demo**
- Game day: kill pod, tiêm latency DB, quan sát SLO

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

## 🗓️ Lộ trình học bài này (1 buổi đọc + 1 buổi game day)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (45') | §1–§6 | E1, E2, E3, E4 | viết được một phiếu thí nghiệm có điều kiện dừng |
| 2 (120') | §7–§10 | [lab/](./lab/README.md), E5–E8 | một giả thuyết *bị bác bỏ*, và bạn vui vì điều đó |

**Hướng tiếp cận:** làm trên giấy trước. Lấy sơ đồ kiến trúc, chỉ vào từng mũi tên: "cái này chậm 5 giây thì sao?". Nửa số vấn đề lộ ra trước khi chạy lệnh nào.

## 1. Vấn đề: tại sao phải biết cái này?

Bạn có retry, circuit breaker, ba bản, failover DB. Tất cả đã *cấu hình*. Chưa cái nào từng *chạy*. Đêm DB chính chết thật: failover xong trong 40 giây, nhưng pool giữ kết nối tới IP cũ thêm 15 phút, vì không ai đặt `maxLifetime`.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** diễn tập chữa cháy. Báo trước cho tòa nhà, có người bấm giờ, và phát hiện ra cửa thoát hiểm tầng 4 bị khóa. Phát hiện vào ngày diễn tập thì chỉ hơi ngượng.

```mermaid
flowchart LR
    S["1. steady state<br/>đo bằng SLI"] --> H["2. giả thuyết<br/>hỏng X → SLI vẫn trong ngưỡng"]
    H --> B["3. thu nhỏ<br/>blast radius + điều kiện dừng"]
    B --> R["4. tiêm lỗi"]
    R --> O{"5. đúng như đoán?"}
    O -->|đúng| W["mở rộng phạm vi,<br/>tự động hóa"]
    O -->|sai| F["dừng, sửa, làm lại"]
    F --> H
```
**Chỗ ẩn dụ không còn đúng:** diễn tập cháy không đốt nhà. Ở đây bạn *thật sự* tiêm lỗi, nên nút dừng phải được thử trước khi bắt đầu.

## 3. Cơ chế bên trong

### 3.1 Chaos engineering khác "phá cho vui" ở đâu?
| | Phá cho vui | Thí nghiệm |
| :--- | :--- | :--- |
| Trước | "tắt thử xem" | giả thuyết viết ra, có số |
| Phạm vi | không biết | giới hạn, đã tính ai bị ảnh hưởng |
| Trong lúc | nhìn log | nhìn SLI, có ngưỡng dừng |
| Dừng | hoảng | một lệnh, *đã thử* |
| Sau | "ồ, hỏng thật" | hành động có chủ, chạy lại để xác nhận |
| Người khác | ngạc nhiên | được báo trước |

Giả thuyết phải *có thể sai*. "Xem chuyện gì xảy ra" không phải giả thuyết.

### 3.2 Phiếu thí nghiệm
1. **Steady state:** SLI bình thường, ví dụ 99,95% thành công, p99 240 ms, 80 rps.
2. **Giả thuyết:** "Khi một trong 3 pod `inventory` bị giết, tỉ lệ thành công của `/orders` không xuống dưới 99,9% trong bất kỳ phút nào."
3. **Lỗi tiêm**, thời lượng.
4. **Blast radius:** môi trường, % traffic, dữ liệu nào.
5. **Điều kiện dừng:** thành công < 98% trong 30 giây, hoặc bất kỳ ai nói "dừng".
6. **Cách dừng**, đã thử lúc nào.
7. **Ai có mặt, ai đã được báo.**

### 3.3 Bắt đầu chaos khi hệ thống chưa có SLO được không?
**Được ở dev/staging, không nên ở production.** Không có SLI thì không biết thí nghiệm "đạt" hay không, và nguy hiểm hơn: không biết khi nào phải *dừng*.

Thứ tự tối thiểu trước khi vào production:
1. Có RED metric nhìn được trong 5 giây ([OBS-04](../04-grafana-red-use/README.md)).
2. Có cách phục hồi dưới một phút.
3. Còn error budget. Hết ngân sách thì không thí nghiệm.
4. Đã qua staging.

Chưa có SLO chính thức vẫn khởi đầu tốt được: lấy "tỉ lệ thành công do công cụ tải thấy" làm steady state. Và làm chaos ở staging là lý do rất tốt để *bắt đầu* có SLI.

### 3.4 Tiêm lỗi gì, theo thứ tự đáng làm
| Lỗi | Hay lộ ra |
| :--- | :--- |
| **Phụ thuộc chậm** (+2 giây) | thiếu timeout, thread/pool cạn, lan ngược |
| Giết một pod | graceful shutdown, readiness, 502 lúc thay |
| Phụ thuộc trả 500 / đứt kết nối | retry chồng tầng, không có fallback |
| DB failover | kết nối cũ, DNS cache, transaction dở |
| Mất gói 1–5% | latency đuôi, retry |
| Đĩa đầy, CPU bị chiếm | log chặn app, throttle |
| Đồng hồ lệch | token hết hạn, khóa phân tán |
| Mất một AZ | dồn tải lên phần còn lại, thiếu headroom |

"Chậm" đứng đầu vì chết thì phát hiện trong mili giây (refused), chậm thì giữ tài nguyên của *bạn* suốt thời gian chờ ([ARCH-09](../../../01-software-engineering/backend-architecture/09-circuit-breaker-bulkhead/README.md)).

### 3.5 Công cụ
- **`kubectl delete pod`**: công cụ chaos đầu tiên, miễn phí.
- **Toxiproxy**: proxy TCP đứng giữa app và phụ thuộc; thêm trễ, cắt, bóp băng thông qua API. Chạy được trong Testcontainers → chaos *trong test tự động*.
- **Chaos Mesh / Litmus**: CRD trong Kubernetes: `PodChaos`, `NetworkChaos`, `IOChaos`, `TimeChaos`.
- **AWS FIS**: mức hạ tầng, có điều kiện dừng gắn với CloudWatch alarm.

### 3.6 Game day
Buổi 2 giờ, cả đội. Trước: phiếu, báo trước, kiểm nút dừng. Trong: một người điều khiển, một người nhìn SLI, một người ghi. Mỗi thí nghiệm ≤ 10 phút, nghỉ để về steady state. Sau: 20 phút chốt hành động. Kiểm luôn phần *con người*: cảnh báo có kêu, runbook có đúng, ai biết gọi ai?

## 4. Code minh họa

### 4.1 Sai
```bash
kubectl delete pod --all -n prod     # không giả thuyết, không giới hạn, không báo ai
```

### 4.2 Đúng: Toxiproxy trong test
```java
@Testcontainers
class OrdersResilienceTest {
    static final Network network = Network.newNetwork();

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16").withNetwork(network).withNetworkAliases("db");

    @Container
    static final ToxiproxyContainer toxiproxy =
            new ToxiproxyContainer("ghcr.io/shopify/toxiproxy:2.9.0").withNetwork(network);

    @Test
    void slowDatabaseFailsFastInsteadOfHoldingThreads() throws Exception {
        ToxiproxyClient client = new ToxiproxyClient(toxiproxy.getHost(), toxiproxy.getControlPort());
        Proxy proxy = client.createProxy("db", "0.0.0.0:8666", "db:5432");
        String url = "jdbc:postgresql://%s:%d/%s".formatted(toxiproxy.getHost(), toxiproxy.getMappedPort(8666), postgres.getDatabaseName());
        OrderRepository orders = TestApp.repository(url, postgres.getUsername(), postgres.getPassword(), Duration.ofSeconds(1));

        proxy.toxics().latency("slow", ToxicDirection.DOWNSTREAM, 5_000);
        long start = System.nanoTime();
        assertThrows(DataAccessException.class, () -> orders.findById(1L));
        assertTrue(Duration.ofNanos(System.nanoTime() - start).compareTo(Duration.ofSeconds(2)) < 0);

        proxy.toxics().get("slow").remove();
        assertDoesNotThrow(() -> orders.findById(1L));       // phục hồi mà không khởi động lại
    }
}
```
Khẳng định cuối bắt được lớp lỗi hay bị quên: hệ *không tự hồi phục* sau khi phụ thuộc đã khỏe.

Chaos Mesh, có thời lượng nên tự hết:
```yaml
apiVersion: chaos-mesh.org/v1alpha1
kind: NetworkChaos
metadata: { name: inventory-slow, namespace: shop-staging }
spec:
  action: delay
  mode: one
  selector: { namespaces: [shop-staging], labelSelectors: { app: inventory } }
  delay: { latency: 2s, jitter: 200ms }
  duration: 5m
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `mode: one` | chỉ một phần nhỏ khách có thể bị | giới hạn phạm vi |
| `duration` trong manifest | tự dừng khi người điều khiển mất mạng | không phụ thuộc ai nhớ tắt |
| Chaos trong CI trước | lộ lỗi rẻ nhất | lặp lại được, không cần cluster |

### 4.3 Legacy corner
Monolith trên VM: Toxiproxy trước DB và trước từng đối tác cho 80% giá trị. `tc qdisc add dev eth0 root netem delay 200ms` làm chậm cả card mạng, *kể cả SSH của bạn*: đặt sẵn lệnh tự gỡ (`(sleep 120; tc qdisc del dev eth0 root) &`) trước khi chạy.

## 5. Quan sát & đo đạc
Mỗi thí nghiệm: SLI thấp nhất; thời gian phát hiện; thời gian phục hồi *sau khi gỡ lỗi*; cảnh báo có kêu không. Theo quý: số giả thuyết bị bác bỏ (0 nghĩa là bạn chọn quá dễ), số lỗi tìm thấy trước khi khách thấy.

## 6. Trade-offs & khi nào KHÔNG dùng
Không làm khi: đang có sự cố, hết error budget, trước đợt cao điểm, hoặc *đã biết chắc sẽ hỏng*. Hệ dữ liệu không có backup đã thử khôi phục: làm việc đó trước.

Chaos tự động ở production là đích đến của ít tổ chức. Với đa số đội, bốn game day mỗi năm và vài test Toxiproxy trong CI là rất tốt.

## 7. Cạm bẫy production
1. **Nút dừng chưa thử.**
2. **Tiêm trong DB dùng chung** với đội khác.
3. **Staging không có tải** → giết pod không ai thấy gì. Phải bơm tải.
4. **Chỉ kiểm lúc hỏng, không kiểm lúc hồi phục.**
5. **Quên gỡ** quy tắc mạng.
6. **Tìm ra lỗi mà không sửa** → lần sau hết người tham gia.

## 8. Liên hệ thực tế công việc
- Cơ chế dự phòng nào trong hệ của bạn chưa từng được kích hoạt? Viết giả thuyết cho nó.

## 9. Self-check — Explain-back
1. Ba thứ phân biệt thí nghiệm với phá?
2. Vì sao chậm nguy hiểm hơn chết?
3. Bốn điều cần có trước khi vào production?
4. Vì sao phải kiểm cả lúc hồi phục?
5. Khi nào *không* nên thí nghiệm?

## 10. Cheatsheet 1 trang
- Steady state → giả thuyết → phạm vi + dừng → tiêm → so.
- Chậm > chết. Nhỏ → lớn.
- Toxiproxy (CI), `kubectl delete pod`, Chaos Mesh, FIS.
- Luôn có `duration`.
- Biết sẽ hỏng → sửa, đừng thử.

## 11. Tài liệu tham khảo
- [Principles of Chaos Engineering](https://principlesofchaos.org/) · Rosenthal & Jones, *Chaos Engineering*.
- [Toxiproxy](https://github.com/Shopify/toxiproxy) · [Testcontainers Toxiproxy](https://java.testcontainers.org/modules/toxiproxy/) · [Chaos Mesh](https://chaos-mesh.org/docs/) · [AWS FIS](https://docs.aws.amazon.com/fis/latest/userguide/what-is.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [OBS-12](../12-capacity-planning/README.md)
