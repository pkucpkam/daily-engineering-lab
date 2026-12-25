---
id: CTR-17
title: "HPA, VPA & Cluster Autoscaler"
domain: 02-devops-and-cloud/containers-k8s
phase: Y2Q3
kind: lesson
status: draft
prerequisites: [CTR-16]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CTR-17 · HPA, VPA & Cluster Autoscaler

> **TL;DR** — HPA là một phép chia chạy mỗi 15 giây: `số bản mới = số bản × (hiện tại ÷ mục tiêu)`.
> - Chất lượng của nó = chất lượng của *tín hiệu*. CPU đánh lừa ở app chờ I/O và lúc JVM khởi động.
> - Autoscale **không cứu được cú tăng đột ngột**: từ lúc tăng tải tới lúc có pod sẵn sàng mất 1–5 phút. Phần đó phải có sẵn dư địa.
> - Tăng nhanh, giảm chậm.
> - Nhân số pod cũng nhân số kết nối DB. Đặt `maxReplicas` từ sức chịu của *phụ thuộc*, không từ ngân sách máy.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-16](../16-kustomize/README.md) |

**Phạm vi bắt buộc**
- HPA theo CPU/memory/custom metric
- metrics-server
- KEDA
- scale-up/down behavior
- JVM warmup và autoscaling

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- HPA theo CPU cho app Java có vấn đề gì? → §3.3
- Scale theo Kafka lag làm thế nào? → §3.5

**Ý tưởng lab / demo**
- HPA theo custom metric (request rate) với Prometheus Adapter

**Tài liệu gốc gợi ý**
- Docker docs
- Kubernetes docs
- Kubernetes in Action
- Kubernetes the Hard Way
- Learnk8s blog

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
| 1 (60') | §1–§3.4 | E1, E2, E3 | tính tay được HPA sẽ đặt mấy bản |
| 2 (45') | §3.5–§6 | E4, E5 | cộng được độ trễ từng chặng từ lúc tải tăng tới lúc có thêm sức |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | so HPA theo CPU và theo request bằng biểu đồ |

**Hướng tiếp cận:** hỏi trước: *thứ gì cạn đầu tiên khi tải tăng?* CPU, thread, kết nối DB, hay hàng đợi. Tự động mở rộng theo thứ đó.

## 1. Vấn đề: tại sao phải biết cái này?

Khuyến mãi lúc 12:00. Tải gấp 5 trong 30 giây. HPA phản ứng lúc 12:01, pod mới Ready lúc 12:03, node mới lúc 12:05. Khách nhận lỗi từ 12:00:30 đến 12:05. Và lúc 12:06, 40 pod mở 400 kết nối vào PostgreSQL có `max_connections = 200`.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** máy điều hòa có cảm biến. Đặt cảm biến cạnh bếp thì nó chạy hết công suất dù phòng mát. Và dù cảm biến đúng, phòng 38 độ vẫn cần 10 phút mới mát: muốn mát lúc khách tới thì bật trước.

```mermaid
flowchart LR
    M["metrics-server / Prometheus / KEDA"] --> H["HPA, mỗi 15s"]
    H -->|"đổi replicas"| D["Deployment"]
    D --> P["pod mới"]
    P -->|"không đủ chỗ → Pending"| CA["Cluster Autoscaler / Karpenter"]
    CA --> N["node mới, 1–3 phút"]
    N --> P
    V["VPA"] -.->|"gợi ý request"| D
```
**Chỗ ẩn dụ không còn đúng:** thêm máy lạnh thì luôn mát hơn. Thêm pod khi nút thắt là DB làm mọi thứ *chậm hơn*.

## 3. Cơ chế bên trong

### 3.1 Công thức
```text
mong muốn = ceil( hiện có × giá trị đo ÷ mục tiêu )
```
4 pod, CPU trung bình 90% *của request*, mục tiêu 60% → `ceil(4 × 1,5)` = 6. Chênh trong ±10% thì đứng yên. Nhiều metric: tính riêng, lấy số **lớn nhất**.

"%" là so với **request**, không phải limit hay core. Request quá thấp → luôn trên 100% → mở tối đa. Không có request → HPA không tính được, báo `unknown`.

### 3.2 behavior
Mặc định: tăng nhanh (gấp đôi hoặc +4 pod mỗi 15 giây, lấy cái lớn hơn), giảm sau **cửa sổ ổn định 300 giây**. Đó là lựa chọn tốt: tăng thừa tốn ít tiền, giảm sớm tốn khách. Chống dao động (tăng–giảm liên tục): kéo dài cửa sổ giảm, giới hạn giảm 10–20% mỗi phút.

### 3.3 HPA theo CPU cho app Java có vấn đề gì?
1. **Khởi động giả bận.** JIT biên dịch làm CPU 100% trong 30–60 giây đầu dù chưa có việc. HPA thấy trung bình tăng → thêm pod → lại khởi động → lại cao. K8s có bỏ qua một phần (CPU của pod chưa Ready, và `--horizontal-pod-autoscaler-cpu-initialization-period` mặc định 5 phút) nhưng pod Ready *sớm mà chưa nóng* vẫn làm nhiễu.
2. **App chờ I/O không tốn CPU.** 200 thread cùng chờ DB: CPU 15%, latency 8 giây. HPA thấy "nhàn" và *giảm* số bản.
3. **CPU bị limit chặn trần.** Limit = request thì không bao giờ vượt 100%; mục tiêu 90% gần như không kích hoạt kịp.
4. **Bộ nhớ còn tệ hơn:** JVM giữ heap đã xin; metric bộ nhớ chỉ tăng. HPA theo bộ nhớ sẽ mở rộng và *không bao giờ co lại*. Đừng dùng cho Java.
5. **GC và job nền** tạo đỉnh không liên quan traffic.

Tín hiệu tốt hơn: **request mỗi giây mỗi pod**, **số request đang xử lý** (concurrency), độ dài hàng đợi, tỉ lệ thread bận. Concurrency tốt nhất cho app chờ I/O: theo định luật Little, nó tăng khi *cả* tải hoặc latency tăng. Nhưng cẩn thận: latency tăng vì DB chậm cũng làm nó tăng, và thêm pod lúc đó là đổ dầu vào lửa → `maxReplicas`.

CPU vẫn hợp lý cho app thuần tính toán, và là điểm khởi đầu chấp nhận được khi đặt mục tiêu thấp (50–60%).

### 3.4 Thời gian phản ứng
```text
tải tăng → metric được thu (15–30s) → cửa sổ rate (30–60s) → vòng HPA (≤15s)
→ lập lịch (1s; hoặc 60–180s nếu cần node mới) → kéo image (5–60s) → JVM + readiness (10–60s) → JIT nóng (30–120s)
```
Cộng: tốt nhất ~1,5 phút, có node mới ~5 phút. Hệ quả:
- Dư địa phải chịu được *mức tăng trong khoảng thời gian đó*: mục tiêu 50–60%, không phải 85%.
- Biết trước giờ cao điểm: tăng theo lịch (KEDA cron).
- Rút ngắn từng chặng: image nhỏ, CDS/AOT cho JVM, pod giữ chỗ ưu tiên thấp để luôn có sẵn node.

### 3.5 Scale theo Kafka lag làm thế nào?
**KEDA** đọc lag từ broker, đổi thành metric cho HPA, và làm được điều HPA chuẩn không mặc định làm: về **0**.
```text
số bản = ceil( tổng lag ÷ lagThreshold ),   tối đa = số partition
```
Ba điểm cần hiểu:
1. **Trần là số partition** ([DIST-09](../../../01-software-engineering/distributed-systems/09-kafka-consumer-groups/README.md)): consumer thứ 13 trên 12 partition ngồi chơi. KEDA mặc định tự giới hạn ở đó.
2. **Mỗi lần đổi số bản là một rebalance.** Scale liên tục = rebalance liên tục = xử lý ít hơn. Đặt cửa sổ ổn định dài cả hai chiều; dùng cooperative rebalancing hoặc giao thức consumer mới.
3. **Chọn `lagThreshold` từ thời gian, không từ cảm giác:** một pod xử lý 200 msg/s, chấp nhận trễ 30 giây → threshold = 6.000.

Lag do *một message lỗi chặn partition* không chữa được bằng thêm pod. Nhìn lag theo từng partition trước.

### 3.6 VPA, Cluster Autoscaler, Karpenter
**VPA** chỉnh *request*. Chế độ `Off` (chỉ gợi ý) hữu ích và an toàn. Đừng cho VPA và HPA cùng điều khiển theo CPU.
**Cluster Autoscaler** thêm node khi có pod `Pending` và bớt node khi thừa. **Karpenter** (AWS) chọn thẳng loại máy hợp nhất, nhanh hơn. Cả hai dựa vào *request*: request sai thì chúng sai.
Bớt node = di dời pod: cần PodDisruptionBudget và graceful shutdown.

## 4. Code minh họa

### 4.1 Sai
```yaml
minReplicas: 1                      # một bản: chưa kịp mở rộng đã chết
maxReplicas: 100                    # 100 × pool 10 = 1.000 kết nối DB
metrics: [{ type: Resource, resource: { name: memory, target: { type: Utilization, averageUtilization: 70 } } }]
```

### 4.2 Đúng: theo request/giây, CPU làm lưới
```yaml
apiVersion: autoscaling/v2
kind: HorizontalPodAutoscaler
metadata: { name: orders }
spec:
  scaleTargetRef: { apiVersion: apps/v1, kind: Deployment, name: orders }
  minReplicas: 3
  maxReplicas: 15                   # 15 × pool 10 = 150 < 200 kết nối của DB
  metrics:
    - type: Pods
      pods:
        metric: { name: http_requests_per_second }
        target: { type: AverageValue, averageValue: "60" }
    - type: Resource
      resource: { name: cpu, target: { type: Utilization, averageUtilization: 65 } }
  behavior:
    scaleUp:
      stabilizationWindowSeconds: 0
      policies: [{ type: Percent, value: 100, periodSeconds: 30 }]
    scaleDown:
      stabilizationWindowSeconds: 600
      policies: [{ type: Percent, value: 20, periodSeconds: 60 }]
```
Con số 60 đến từ load test: một pod chịu 100 req/s trước khi p99 vỡ → đặt mục tiêu 60%.

Luật cho prometheus-adapter:
```yaml
rules:
  - seriesQuery: 'http_server_requests_seconds_count{namespace!="",pod!=""}'
    resources: { overrides: { namespace: { resource: namespace }, pod: { resource: pod } } }
    name: { as: http_requests_per_second }
    metricsQuery: 'sum(rate(<<.Series>>{<<.LabelMatchers>>,uri!~"/actuator.*"}[1m])) by (<<.GroupBy>>)'
```

### 4.3 KEDA theo Kafka lag
```yaml
apiVersion: keda.sh/v1alpha1
kind: ScaledObject
metadata: { name: invoice-consumer }
spec:
  scaleTargetRef: { name: invoice-consumer }
  minReplicaCount: 2
  maxReplicaCount: 12               # = số partition
  cooldownPeriod: 600
  triggers:
    - type: kafka
      metadata:
        bootstrapServers: kafka.kafka:9092
        consumerGroup: invoice
        topic: orders.v1
        lagThreshold: "6000"
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| min 3 | một node chết vẫn đủ sức | mở rộng mất vài phút |
| max từ kết nối DB | không tự làm sập DB lúc đông nhất | 15 × 10 < 200 |
| giảm chậm 10 phút | đợt sóng thứ hai không đánh vào lúc vừa co | JVM khởi động lại là đắt |

### 4.4 Legacy corner
VM có Auto Scaling Group: cùng tư duy, chậm hơn ([AWS-03](../../aws-cloud/03-ec2-autoscaling/README.md)). App giữ session trong RAM: thu nhỏ là đuổi người dùng; đưa session ra ngoài trước. App khởi động 5 phút: quên tự động theo tải, dùng lịch.

## 5. Quan sát & đo đạc
```bash
kubectl get hpa -w
kubectl describe hpa orders          # Conditions: AbleToScale, ScalingActive, ScalingLimited
```
Cảnh báo quan trọng: **đang ở `maxReplicas` quá 10 phút** (hết dư địa); `ScalingActive=False` (metric mất, HPA đang mù). Vẽ chung một biểu đồ: request/s, số bản mong muốn, số bản Ready, p99.

## 6. Trade-offs & khi nào KHÔNG dùng
Tải đều, dưới 5 pod: đặt số cố định, đơn giản và đoán trước được. Nút thắt là DB: sửa truy vấn, cache, trước khi mở rộng tầng app. Thêm bộ tự động là thêm một thứ có thể sai lúc 3 giờ sáng.

## 7. Cạm bẫy production
1. **`replicas` trong manifest giằng với HPA** ([CTR-15 E8](../15-helm/exercises.md)).
2. **Sidecar không có request** → HPA theo CPU không tính được. Dùng `ContainerResource` để chỉ xét container chính.
3. **Prometheus chết** → HPA giữ nguyên số bản; nếu đang thấp khi tải lên thì hỏng. Giữ CPU làm metric thứ hai.
4. **Kết nối dài:** pod mới không nhận tải ([CTR-11](../11-services-ingress-cni/README.md)).
5. **Mở rộng theo latency** khi phụ thuộc chậm → nhân đôi áp lực lên phụ thuộc.
6. **Subnet hết IP** → pod mới kẹt.

## 8. Liên hệ thực tế công việc
- Cộng dồn §3.4 cho service của bạn. Nếu tải gấp ba trong một phút, bao lâu là có đủ sức?

## 9. Self-check — Explain-back
1. Công thức HPA và ý nghĩa của "%"?
2. Vì sao CPU thấp mà app Java vẫn quá tải?
3. Vì sao không dùng metric bộ nhớ?
4. Ba điều cần biết khi scale consumer Kafka?
5. `maxReplicas` nên suy ra từ đâu?

## 10. Cheatsheet 1 trang
- `ceil(n × đo/mục tiêu)`; nhiều metric lấy max.
- Mục tiêu 50–60%; min ≥ 3; max theo phụ thuộc.
- Tăng ngay, giảm sau 5–10 phút.
- Kafka: trần = partition, threshold = tốc độ × độ trễ chấp nhận.
- Cảnh báo khi chạm max.

## 11. Tài liệu tham khảo
- Kubernetes: [HPA](https://kubernetes.io/docs/tasks/run-application/horizontal-pod-autoscale/) · [HPA walkthrough](https://kubernetes.io/docs/tasks/run-application/horizontal-pod-autoscale-walkthrough/).
- [KEDA Kafka scaler](https://keda.sh/docs/latest/scalers/apache-kafka/) · [prometheus-adapter](https://github.com/kubernetes-sigs/prometheus-adapter) · [Karpenter](https://karpenter.sh/docs/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CTR-18](../18-debugging-k8s/README.md)
