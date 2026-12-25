---
id: CICD-07
title: "Deployment strategies"
domain: 02-devops-and-cloud/ci-cd-pipelines
phase: Y2Q2
kind: lesson
status: draft
prerequisites: [CICD-06]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CICD-07 · Deployment strategies

> **TL;DR** — Mọi chiến lược không gián đoạn đều có một khoảng *hai phiên bản cùng sống, chung một DB*. Tương thích ngược là điều kiện vào cửa, không phải phần nâng cao.
> - **Recreate:** có gián đoạn. **Rolling:** thay dần. **Blue-green:** đổi hướng một lần. **Canary:** tăng dần theo số đo.
> - Canary cần: metric tách theo phiên bản, nhóm đối chứng, đủ traffic, và tiêu chí dừng viết *trước*.
> - Blue-green chuyển app trong một giây; dữ liệu thì không chuyển ngược được.
> - So nhanh để chọn: [CD-11](../../../01-software-engineering/concept-decisions/deployment-strategy-choice.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q2 |
| **Chủ đề** | CI/CD & Delivery |
| **Tiên quyết** | [CICD-06](../06-supply-chain-security/README.md) |

**Phạm vi bắt buộc**
- recreate, rolling, blue-green, canary
- traffic shifting
- tương thích ngược

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Canary cần những điều kiện gì về observability? → §3.4
- Blue-green với DB dùng chung khó ở đâu? → §3.3

**Ý tưởng lab / demo**
- Canary với Argo Rollouts hoặc ALB weighted

**Tài liệu gốc gợi ý**
- Continuous Delivery (Humble, Farley)
- GitHub Actions docs
- Jenkins docs
- Argo CD docs
- DORA research (dora.dev)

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
| 1 (60') | §1–§3.3 | E1, E2, E3 | vẽ được traffic theo thời gian cho từng chiến lược |
| 2 (60') | §3.4–§6 | E4, E5 | viết được kế hoạch canary một trang, có điều kiện dừng |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | bắt được bản lỗi khi mới ảnh hưởng 10% |

**Hướng tiếp cận:** với mỗi chiến lược, hỏi ba câu: *lúc xấu nhất bao nhiêu người thấy bản lỗi? quay lại bằng thao tác nào? thao tác đó có bị DB chặn không?*

## 1. Vấn đề: tại sao phải biết cái này?

Deploy lúc 14:00, tắt bản cũ, bật bản mới: 90 giây 503. Đổi sang rolling: hết 503, nhưng lần tới bản mới có lỗi tính thuế, và sau 6 phút *toàn bộ* khách dùng nó trước khi ai kịp nhìn. Rolling giải quyết gián đoạn, không giải quyết bản lỗi.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** đổi cầu trong khi xe đang chạy. Recreate: đóng cầu, xây lại. Rolling: thay từng làn. Blue-green: xây cầu thứ hai bên cạnh rồi đổi biển chỉ đường. Canary: cho 1 trong 100 xe qua cầu mới và đứng nhìn.

```mermaid
flowchart LR
    U((100 người)) --> R{"bộ chia traffic"}
    R -->|"95"| S["stable v1 × 9"]
    R -->|"5"| C["canary v2 × 1"]
    S & C --> DB[("một DB chung")]
    S -. "metric version=v1" .-> A["phân tích:<br/>v2 có tệ hơn v1?"]
    C -. "metric version=v2" .-> A
    A -->|"ổn: 5→25→50→100"| R
    A -->|"tệ: về 0"| R
```
**Chỗ ẩn dụ không còn đúng:** hai cây cầu độc lập nhau. Hai phiên bản phần mềm cùng đứng trên *một* móng là DB; bản mới đào móng thì bản cũ sập.

## 3. Cơ chế bên trong

### 3.1 Rolling
Kubernetes: `maxSurge` (được dư bao nhiêu pod) và `maxUnavailable` (được thiếu bao nhiêu). `maxSurge: 1, maxUnavailable: 0`: luôn đủ sức chứa. Pod mới *ready* thì mới gỡ một pod cũ. Nghĩa là toàn bộ sự an toàn dựa vào readiness probe: nó chỉ hỏi "nhận request được chưa", không hỏi "tính thuế đúng không".

`minReadySeconds: 30` bắt pod phải khỏe liên tục 30 giây: bắt được loại chết sau khi khởi động.

### 3.2 Hai phiên bản cùng sống: phải tương thích những gì?
| Bề mặt | Ví dụ vỡ |
| :--- | :--- |
| Schema DB | v2 đổi tên cột, v1 đang đọc cột cũ |
| Dữ liệu | v2 ghi trạng thái `ON_HOLD`, v1 không biết giá trị đó |
| Cache | v2 ghi định dạng mới vào cùng khóa Redis, v1 đọc và ném lỗi |
| Message | v2 phát sự kiện dạng mới, consumer v1 không hiểu |
| Phiên đăng nhập | người dùng nhảy qua lại giữa hai bản |
| API nội bộ và JS ở trình duyệt | trang tải từ v2 gọi API rơi vào v1 |

Quy tắc: **bản N phải sống được với dữ liệu của N+1**. Làm bằng hai lần deploy: lần một *đọc được* cả hai dạng, lần hai mới *ghi* dạng mới. Với DB: [CICD-10](../10-db-migration-expand-contract/README.md).

### 3.3 Blue-green với DB dùng chung khó ở đâu?
1. **Trước khi chuyển:** green cần schema mới, nhưng blue đang phục vụ khách trên chính DB đó. Migration phải không phá blue.
2. **Khi chuyển:** request đang bay ở blue vẫn ghi vào DB trong vài giây sau khi green đã nhận traffic. Job định kỳ có thể chạy ở *cả hai*.
3. **Khi quay lại:** green đã ghi 20 phút dữ liệu. Blue có đọc được không? Nếu green điền cột mới mà blue không biết, khi blue sửa dòng đó thì dữ liệu lệch.
4. **Hai bộ connection pool** cùng mở: dễ vượt `max_connections` ([DB-15](../../../01-software-engineering/database/README.md)).

Tách hẳn DB cho green cần đồng bộ hai chiều: thường khó hơn bài toán ban đầu. Vì vậy trên thực tế: DB dùng chung + expand–contract, và green *không* chạy job nền cho tới khi được chuyển.

### 3.4 Canary cần những điều kiện gì về observability?
1. **Metric có nhãn phiên bản.** Không tách được v1 và v2 thì 5% lỗi của canary chìm trong trung bình: canary lỗi 20% với 5% traffic chỉ nâng lỗi tổng thêm 1 điểm.
2. **Nhóm đối chứng đúng.** So với *baseline*: pod v1 mới khởi động cùng lúc, cùng cỡ. So với v1 đã chạy ba ngày thì canary luôn "chậm hơn" vì JVM chưa nóng, cache trống.
3. **Đủ mẫu.** Muốn phát hiện lỗi tăng từ 0,5% lên 2% một cách tin cậy cần cỡ một nghìn request mỗi bên. Ở 5% của 20 req/s: 1 req/s → hơn 15 phút mỗi bậc.
4. **Metric nghiệp vụ,** không chỉ 5xx: tỉ lệ đặt hàng thành công, giá trị trung bình. Lỗi tính thuế trả về HTTP 200.
5. **Tiêu chí viết trước:** "dừng nếu tỉ lệ lỗi canary > baseline + 1 điểm trong 5 phút, hoặc p99 > 1,3×". Nghĩ ra ngưỡng *sau khi* nhìn biểu đồ là tự thuyết phục mình.
6. **Độ trễ metric nhỏ hơn bước canary.** Scrape 60 giây + bước 2 phút = quyết định trên hai điểm dữ liệu.

Thiếu những điều này, hãy dùng rolling và để tiền vào test.

### 3.5 Chia traffic
| Cách | Độ mịn | Ghi chú |
| :--- | :--- | :--- |
| Theo số pod | 1/10 pod = 10% | không cần gì thêm; muốn 1% phải có 100 pod |
| ALB weighted target group | 0–999 trọng số | có sẵn trên AWS |
| Ingress/Gateway API, service mesh | theo %, header, cookie | thêm thành phần |
| Theo người dùng (hash) | ổn định cho từng người | tránh nhảy qua lại giữa hai bản; gần với [feature flag](../08-feature-flags/README.md) |

Chia ngẫu nhiên từng request: một người có thể thấy hai giao diện xen kẽ. Bật stickiness khi điều đó gây hại.

### 3.6 Dark launch và shadow
Sao chép request sang v2, bỏ câu trả lời. Đo được hiệu năng và so kết quả mà khách không bị ảnh hưởng. Nguy hiểm với thao tác *ghi*: gửi email hai lần, trừ tiền hai lần.

## 4. Code minh họa

### 4.1 Rolling an toàn
```yaml
spec:
  replicas: 6
  minReadySeconds: 20
  progressDeadlineSeconds: 300
  strategy:
    type: RollingUpdate
    rollingUpdate: { maxSurge: 1, maxUnavailable: 0 }
```

### 4.2 Canary với Argo Rollouts
```yaml
apiVersion: argoproj.io/v1alpha1
kind: Rollout
metadata: { name: orders }
spec:
  replicas: 6
  selector: { matchLabels: { app: orders } }
  template:
    metadata: { labels: { app: orders } }
    spec:
      containers:
        - name: app
          image: ghcr.io/acme/orders@sha256:4f2a…
  strategy:
    canary:
      canaryService: orders-canary
      stableService: orders-stable
      trafficRouting:
        nginx: { stableIngress: orders }
      steps:
        - setWeight: 5
        - pause: { duration: 10m }
        - analysis: { templates: [{ templateName: error-rate }] }
        - setWeight: 25
        - pause: { duration: 10m }
        - setWeight: 50
        - pause: { duration: 10m }
```
Phần phân tích: [CICD-09](../09-automated-rollback/README.md).

### 4.3 ALB weighted bằng Terraform
```hcl
resource "aws_lb_listener_rule" "orders" {
  listener_arn = aws_lb_listener.https.arn
  condition {
    path_pattern { values = ["/orders*"] }
  }
  action {
    type = "forward"
    forward {
      target_group {
        arn    = aws_lb_target_group.stable.arn
        weight = 100 - var.canaryPercent
      }
      target_group {
        arn    = aws_lb_target_group.canary.arn
        weight = var.canaryPercent
      }
    }
  }
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Dừng 10 phút mỗi bậc | lỗi chỉ chạm ~5% khách | đủ mẫu để phân biệt |
| `maxUnavailable: 0` | deploy giờ cao điểm không giảm sức chứa | chỉ gỡ khi có bản thay |
| Image theo digest | hai bậc chạy cùng một bản | tag có thể bị đẩy đè |

### 4.4 Legacy corner
Hai máy JBoss sau một load balancer: rolling bằng tay là rút máy A khỏi LB → chờ hết phiên → deploy → thử qua cổng nội bộ → đưa vào → lặp lại với B. Đó cũng là canary 50%: hãy *dừng 15 phút* sau máy A và so log hai máy. Không cần công cụ mới, chỉ cần kỷ luật.

## 5. Quan sát & đo đạc
- Đánh dấu thời điểm deploy trên mọi dashboard.
- Bốn chỉ số DORA: tần suất deploy, thời gian từ commit tới production, tỉ lệ deploy gây lỗi, thời gian phục hồi.
- Trong mỗi lần deploy: số request lỗi, đo từ *phía client*, không phải từ pod.

## 6. Trade-offs & khi nào KHÔNG dùng
Xem [CD-11](../../../01-software-engineering/concept-decisions/deployment-strategy-choice.md). Tóm lại: ít traffic → rolling + kiểm tra khói tự động; canary cho service lớn có metric tốt; blue-green khi khởi động chậm hoặc cần quay lại tức thì.

## 7. Cạm bẫy production
1. **Migration phá vỡ** chạy trước rolling → bản cũ lỗi trong suốt lúc deploy.
2. **Rơi request khi tắt pod:** thiếu `preStop` và graceful shutdown ([CTR-08](../../containers-k8s/08-pod-lifecycle-probes/README.md)).
3. **Canary cho consumer/cron:** không có "5% traffic"; bản lỗi có thể xử lý cả partition.
4. **Cache dùng chung không có phiên bản trong khóa.**
5. **Canary chết ngay từ đầu** nên không có request nào → "0 lỗi" → được thăng lên. Yêu cầu số request tối thiểu.
6. **HPA trên stable** co lại vì nhường traffic cho canary, rồi thiếu sức khi quay lại.

## 8. Liên hệ thực tế công việc
- Lấy ba lần deploy gần nhất: bản cũ có chạy được với schema mới không? Nếu không, "quay lại" ở chỗ bạn chỉ là lý thuyết.

## 9. Self-check — Explain-back
1. Rolling không bảo vệ khỏi loại lỗi nào?
2. Kể bốn bề mặt cần tương thích ngoài API.
3. Ba điểm khó của blue-green với DB chung?
4. Vì sao so canary với bản cũ đang chạy lâu là không công bằng?
5. Vì sao "0 lỗi" ở canary có thể là tin xấu?

## 10. Cheatsheet 1 trang
- N sống được với dữ liệu của N+1.
- Đọc cả hai dạng trước, ghi dạng mới sau.
- Canary: nhãn phiên bản + baseline + đủ mẫu + ngưỡng viết trước.
- Blue-green: giữ blue tới khi hết khả năng cần quay lại.
- Đo lỗi từ phía client trong lúc deploy.

## 11. Tài liệu tham khảo
- [Kubernetes Deployments](https://kubernetes.io/docs/concepts/workloads/controllers/deployment/) · [Argo Rollouts](https://argo-rollouts.readthedocs.io/) · [ALB weighted target groups](https://docs.aws.amazon.com/elasticloadbalancing/latest/application/load-balancer-listeners.html).
- Google SRE Workbook, [Canarying Releases](https://sre.google/workbook/canarying-releases/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CICD-08](../08-feature-flags/README.md)
