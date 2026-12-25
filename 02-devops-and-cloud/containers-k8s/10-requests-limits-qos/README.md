---
id: CTR-10
title: "Requests, Limits & QoS"
domain: 02-devops-and-cloud/containers-k8s
phase: Y2Q3
kind: lesson
status: draft
prerequisites: [CTR-09]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CTR-10 · Requests, Limits & QoS

> **TL;DR** — **Request** là số bạn *đặt chỗ*, scheduler dùng nó. **Limit** là *trần*, kernel ép nó. Hai con số trả lời hai câu khác nhau.
> - Vượt **CPU** limit: bị *hãm* (chậm). Vượt **memory** limit: bị *giết* (OOMKilled).
> - Bộ nhớ: đặt `request = limit`. CPU: luôn đặt request; limit thì cân nhắc, nhiều app latency thấp nên bỏ.
> - Trung bình CPU 30% vẫn có thể bị hãm nặng: giới hạn tính theo từng khung **100 ms**.
> - Node cạn bộ nhớ: pod dùng *vượt request* bị đuổi trước.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-09](../09-workloads/README.md) |

**Phạm vi bắt buộc**
- scheduling dựa trên requests
- CPU throttling (CFS)
- memory limit → OOMKilled
- QoS class
- LimitRange, ResourceQuota

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Đặt CPU limit có nên không? → §3.4
- Pod bị Evicted vì sao? → §3.5

**Ý tưởng lab / demo**
- Quan sát CPU throttling của JVM với limit thấp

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
| 1 (60') | §1–§3.3 | E1, E2, E3 | tính được một request bị hãm bao lâu từ limit và số thread |
| 2 (45') | §3.4–§6 | E4, E5 | bảo vệ được lựa chọn có/không CPU limit cho một service |
| 3 (60') | §7–§10 | [lab/](./lab/README.md), E6–E8 | thấy p99 tăng trong khi CPU trung bình "ổn" |

**Hướng tiếp cận:** tách hai tài nguyên. CPU *nén được* (thiếu thì chậm), bộ nhớ *không nén được* (thiếu thì chết). Đừng dùng một quy tắc cho cả hai.

## 1. Vấn đề: tại sao phải biết cái này?

p99 = 900 ms, CPU trung bình 35% của limit. Mọi người tìm truy vấn chậm hai ngày. Nguyên nhân: 8 thread cùng chạy, đốt hết 50 ms quota trong 6 ms đầu, rồi cả tiến trình bị đóng băng 94 ms. Dashboard lấy trung bình 1 phút nên không thấy gì.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** nhà hàng. *Request* là bàn đặt trước: nhà hàng giữ chỗ, không nhận quá số bàn. *Limit CPU* là quy định "mỗi bàn chỉ được gọi món trong 5 phút mỗi 10 phút": bếp rảnh cũng phải ngồi chờ. *Limit memory* là sức chứa của ghế: ngồi quá thì ghế gãy.

```mermaid
flowchart LR
    R["requests"] --> S["scheduler: node nào còn chỗ?"]
    R --> W["cgroup cpu.weight<br/>chia CPU khi TRANH NHAU"]
    L["limits.cpu"] --> Q["cgroup cpu.max<br/>quota mỗi 100 ms → hãm"]
    M["limits.memory"] --> K["cgroup memory.max → OOM kill"]
    R --> E["thứ tự bị đuổi khi node cạn bộ nhớ"]
```
**Chỗ ẩn dụ không còn đúng:** bàn đặt trước mà vắng thì để trống. CPU đã đặt mà không dùng thì *người khác dùng được ngay*; đặt trước chỉ đảm bảo bạn lấy lại được khi cần.

## 3. Cơ chế bên trong

### 3.1 Request: đặt chỗ
Scheduler cộng *request* của các pod trên node, không nhìn mức dùng thật. Node 4 core có pod đặt tổng 3,8 core mà dùng 0,5 vẫn là "đầy". Đặt request quá cao: tốn tiền. Quá thấp: node bị nhồi, mọi pod chậm khi cùng bận.

Trên node, request CPU thành `cpu.weight`: khi tranh nhau, chia theo tỉ lệ request. Khi rảnh, ai cũng dùng được phần dư.

### 3.2 CPU limit: quota theo khung 100 ms
`limits.cpu: 500m` → `cpu.max = 50000 100000`: 50 ms CPU trong mỗi 100 ms, **cộng của mọi thread**.

```text
Một request cần 40 ms CPU:
  1 thread:            40 ms CPU trong khung đầu        → 40 ms
  8 thread cùng bận:   50 ms quota ÷ 8 = 6,25 ms là hết → đứng chờ tới khung sau
  Tổng việc 8 × 40 = 320 ms CPU → cần 7 khung           → ~600–700 ms
```
Node có thể đang rảnh 90%; không liên quan.

JVM nặng gánh ở đây: GC song song, JIT, pool thread đều chạy cùng lúc. Số `availableProcessors()` tính từ limit, làm tròn lên: 500m → 1, và JVM chọn SerialGC ([CTR-04](../04-jvm-in-containers/README.md)). Ai đó đặt `-XX:ActiveProcessorCount=8` để "nhanh hơn" là tự làm trường hợp 8 thread ở trên.

Đo: `container_cpu_cfs_throttled_periods_total / container_cpu_cfs_periods_total`. Trên 5–10% ở service cần latency thấp là đáng xử lý.

### 3.3 Memory limit
Vượt là kernel giết: `OOMKilled`, exit 137, không có exception. Bộ nhớ tính cả heap, metaspace, stack, direct buffer. Ngân sách: [CTR-04 §4.2](../04-jvm-in-containers/README.md).

`request < limit` với bộ nhớ là *hứa nhiều hơn mình có*: node cộng theo request, mọi pod cùng dùng tới limit thì node cạn, và pod bị đuổi hoặc bị giết dù chưa vượt limit của chính nó. Với JVM, bộ nhớ gần như phẳng sau khi nóng: đặt bằng nhau.

### 3.4 Đặt CPU limit có nên không?
**Lý lẽ bỏ limit:** request đã bảo vệ hàng xóm khi tranh nhau (chia theo trọng số). Limit chỉ cấm dùng phần *đang rảnh*. Khởi động JVM cần nhiều CPU: limit 500m biến 15 giây thành 60 giây.

**Lý lẽ giữ limit:**
- Hiệu năng *đoán trước được*: không có limit, hôm nay node rảnh chạy nhanh, mai node đầy chạy chậm; bạn không biết sức chứa thật.
- Cluster nhiều khách thuê, tính tiền theo phần.
- `Guaranteed` QoS kèm static CPU manager để ghim core.
- Pod không ai đặt request đúng: limit là hàng rào cuối.

**Đề xuất:**

| Loại | Request CPU | Limit CPU |
| :--- | :--- | :--- |
| API cần latency, cluster nội bộ | sát mức dùng p95 | **bỏ** |
| Batch, build | thấp | có, hoặc để ưu tiên thấp |
| Nhiều khách thuê | bắt buộc | có, ≥ 2× request |
| Đang đo sức chứa | = limit | có, để kết quả lặp lại được |

Bỏ limit thì *phải* có request đúng. Bỏ cả hai là tệ nhất. Và JVM khi không có limit thấy *toàn bộ* core của node: 64 core → hàng chục thread GC. Đặt `-XX:ActiveProcessorCount` theo request đã làm tròn lên.

### 3.5 Pod bị Evicted vì sao?
Kubelet tự đuổi pod khi **node** cạn: `memory.available < 100Mi`, `nodefs.available < 10%`… (mặc định, chỉnh được). Đây là chuyện khác `OOMKilled`:

| | OOMKilled | Evicted |
| :--- | :--- | :--- |
| Ai ra tay | kernel | kubelet |
| Vì | container vượt *limit của nó* (hoặc node cạn đột ngột) | *node* cạn bộ nhớ hoặc **đĩa** |
| Sau đó | container chạy lại tại chỗ | pod `Failed`, bản mới tạo nơi khác |
| Dấu vết | `lastState.terminated.reason` | `status.reason: Evicted`, `status.message` nói thiếu gì |

Thứ tự bị đuổi: pod dùng **vượt request** trước; rồi theo `priorityClass`; rồi theo mức vượt nhiều hay ít.

Nguyên nhân hay bị quên là **đĩa**: log ghi vào file trong container, `emptyDir` phình. Đặt `ephemeral-storage` request/limit, ghi log ra stdout.

### 3.6 QoS class
Suy ra tự động từ request/limit:
- **Guaranteed:** mọi container có request = limit cho cả CPU và memory.
- **Burstable:** có ít nhất một request/limit.
- **BestEffort:** không có gì. Chết đầu tiên.

QoS quyết định `oom_score_adj` khi kernel phải chọn nạn nhân. Bỏ CPU limit làm pod thành Burstable; nếu memory request = limit thì rủi ro thực tế gần như Guaranteed về bộ nhớ, vì pod không bao giờ vượt request.

### 3.7 LimitRange và ResourceQuota
**LimitRange:** mặc định và biên cho *từng container* trong namespace. **ResourceQuota:** tổng của *cả namespace*. Có quota CPU thì pod không khai request CPU bị từ chối tạo; LimitRange điền mặc định để tránh việc đó. Pod bị quota chặn không hiện `Pending`: nó *không tồn tại*; xem event của ReplicaSet.

## 4. Code minh họa

### 4.1 Sai
```yaml
resources:
  requests: { cpu: 100m, memory: 256Mi }    # chép từ blog
  limits:   { cpu: 500m, memory: 2Gi }      # hứa 256Mi, dùng 2Gi: node cạn là chết
env: [{ name: JAVA_TOOL_OPTIONS, value: "-Xmx2g" }]   # heap = limit, không chừa chỗ cho phần ngoài heap
```

### 4.2 Đúng: API latency thấp
```yaml
resources:
  requests: { cpu: "1", memory: 1Gi, ephemeral-storage: 1Gi }
  limits:   { memory: 1Gi, ephemeral-storage: 2Gi }        # không có CPU limit, có chủ đích
env:
  - name: JAVA_TOOL_OPTIONS
    value: "-XX:MaxRAMPercentage=65 -XX:ActiveProcessorCount=2"
```

### 4.3 Hàng rào cho namespace
```yaml
apiVersion: v1
kind: LimitRange
metadata: { name: defaults, namespace: team-a }
spec:
  limits:
    - type: Container
      defaultRequest: { cpu: 100m, memory: 256Mi }
      default: { memory: 256Mi }                            # chỉ limit bộ nhớ
      max: { memory: 4Gi }
---
apiVersion: v1
kind: ResourceQuota
metadata: { name: total, namespace: team-a }
spec:
  hard: { requests.cpu: "20", requests.memory: 40Gi, limits.memory: 40Gi, persistentvolumeclaims: "10" }
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Memory request = limit | không chết vì hàng xóm | node không hứa quá số có |
| Không CPU limit cho API | p99 không nhảy khi có GC | dùng được CPU rảnh của node |
| `ActiveProcessorCount=2` | số thread đoán trước được | JVM không thấy 64 core |

### 4.4 Chọn con số
1. Chạy tải giống thật ([PERF: load test](../../../01-software-engineering/performance/README.md)).
2. Bộ nhớ: đỉnh `working_set` sau khi nóng × 1,2.
3. CPU request: p95 mức dùng lúc cao điểm. HPA tính theo % của request, nên số này còn quyết định *khi nào mở rộng* ([CTR-17](../17-hpa-autoscaling/README.md)).
4. Xem lại mỗi quý; VPA chế độ khuyến nghị cho con số sẵn.

### 4.5 Legacy corner
Java 7/8 bản cũ (trước 8u191) không biết cgroup: thấy RAM và core của *node*. Phải đặt tay `-Xmx`, `-XX:ParallelGCThreads`, `-XX:CICompilerCount`. VM cũng có hiện tượng tương tự hãm: "CPU steal" trên máy T-series hết tín dụng ([AWS-03](../../aws-cloud/03-ec2-autoscaling/README.md)).

## 5. Quan sát & đo đạc
```promql
# tỉ lệ khung bị hãm
sum by (pod) (rate(container_cpu_cfs_throttled_periods_total{container="app"}[5m]))
  / sum by (pod) (rate(container_cpu_cfs_periods_total{container="app"}[5m]))
# đặt chỗ mà không dùng
sum(kube_pod_container_resource_requests{resource="cpu"}) - sum(rate(container_cpu_usage_seconds_total{container!=""}[1h]))
```
Trong pod: `cat /sys/fs/cgroup/cpu.stat` → `nr_periods`, `nr_throttled`, `throttled_usec`.

## 6. Trade-offs & khi nào KHÔNG dùng
Chật → rẻ, rủi ro. Rộng → đắt, yên. Đa số cluster dùng thật 20–40% CPU đã đặt: có tiền để tiết kiệm, nhưng bắt đầu từ service ít quan trọng.

Cluster học tập một mình: không cần quota; vẫn nên có request để tập.

## 7. Cạm bẫy production
1. **Không đặt gì** → BestEffort, chết đầu tiên.
2. **Nhìn CPU trung bình** để loại trừ throttling.
3. **Limit CPU thấp + liveness timeout 1 giây** → giết nhầm ([CTR-08](../08-pod-lifecycle-probes/README.md)).
4. **Sidecar không có request** → làm hỏng phép tính HPA và QoS.
5. **Tăng `-Xmx` khi OOMKilled** → chết sớm hơn ([INC-13](../../../03-production-troubleshooting/incident-labs/13-container-oomkilled/README.md)).
6. **`1` CPU không giống nhau** giữa các dòng máy.

## 8. Liên hệ thực tế công việc
- Service lớn nhất của bạn: request, limit, mức dùng p95, tỉ lệ bị hãm. Biết được mấy trong bốn số?

## 9. Self-check — Explain-back
1. Scheduler nhìn số nào, kernel ép số nào?
2. Vì sao CPU trung bình thấp mà vẫn bị hãm?
3. Hai lý lẽ bỏ và hai lý lẽ giữ CPU limit?
4. OOMKilled khác Evicted ở ba điểm nào?
5. Vì sao memory request nên bằng limit cho JVM?

## 10. Cheatsheet 1 trang
- Memory: request = limit = đỉnh × 1,2.
- CPU: request ≈ p95; limit: bỏ cho API, giữ cho nhiều khách thuê.
- `cpu.stat`: `nr_throttled / nr_periods`.
- 137 + OOMKilled = vượt limit; Evicted = node cạn (xem cả đĩa).

## 11. Tài liệu tham khảo
- Kubernetes: [Resource management](https://kubernetes.io/docs/concepts/configuration/manage-resources-containers/) · [QoS](https://kubernetes.io/docs/concepts/workloads/pods/pod-qos/) · [Node-pressure eviction](https://kubernetes.io/docs/concepts/scheduling-eviction/node-pressure-eviction/).
- Kernel docs, [CFS bandwidth control](https://docs.kernel.org/scheduler/sched-bwc.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CTR-11](../11-services-ingress-cni/README.md)
