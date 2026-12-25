---
id: CTR-09
title: "Deployment, StatefulSet, DaemonSet, Job"
domain: 02-devops-and-cloud/containers-k8s
phase: Y2Q3
kind: lesson
status: draft
prerequisites: [CTR-08]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CTR-09 · Deployment, StatefulSet, DaemonSet, Job

> **TL;DR** — Chọn workload theo một câu: *các pod có thay thế được cho nhau không?*
> - **Deployment:** thay được. Mặc định cho app không trạng thái.
> - **StatefulSet:** không thay được: mỗi pod có tên, ổ đĩa, thứ tự riêng.
> - **DaemonSet:** mỗi node một pod (thu log, metric). **Job/CronJob:** chạy xong thì thôi.
> - StatefulSet cho bạn *danh tính ổn định*, không cho sao chép dữ liệu, bầu leader hay backup.
> - Rollout kẹt không tự lùi: phải `rollout undo`, hoặc để pipeline làm.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-08](../08-pod-lifecycle-probes/README.md) |

**Phạm vi bắt buộc**
- ReplicaSet
- rollout & rollback
- StatefulSet identity và storage
- DaemonSet
- Job/CronJob

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Khi nào cần StatefulSet? → §3.3
- Rollout bị kẹt xử lý thế nào? → §3.2

**Ý tưởng lab / demo**
- Triển khai PostgreSQL bằng StatefulSet và app bằng Deployment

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
| 1 (60') | §1–§3.3 | E1, E2, E3 | chọn đúng loại cho 8 tình huống, nói được vì sao |
| 2 (45') | §3.4–§6 | E4, E5 | cấu hình CronJob không chạy chồng, không chạy bù loạn |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | app + PostgreSQL chạy, xóa pod DB mà dữ liệu còn |

**Hướng tiếp cận:** bắt đầu bằng Deployment, chỉ chuyển khi nêu được *cụ thể* thứ mà Deployment không cho.

## 1. Vấn đề: tại sao phải biết cái này?

Ai đó chạy PostgreSQL bằng Deployment, 1 bản, có PVC. Rolling update tạo pod mới *trước khi* tắt pod cũ: hai tiến trình PostgreSQL cùng nhắm một thư mục dữ liệu, hoặc pod mới kẹt vì ổ đang gắn ở node khác. Ở chỗ khác, CronJob đối soát chạy 70 phút trong khi lịch mỗi giờ một lần: ba bản chạy chồng, đối soát trùng ba lần.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** Deployment là đội taxi: chiếc nào tới cũng được. StatefulSet là đội bóng: số 0 là thủ môn, số 0 nghỉ thì người thay cũng phải mặc áo số 0 và đứng đúng chỗ đó. DaemonSet là bảo vệ: mỗi tòa nhà một người. Job là thợ sửa ống nước: xong thì về.

```mermaid
flowchart TB
    D["Deployment orders"] --> R1["ReplicaSet v1: 0"] & R2["ReplicaSet v2: 3"]
    R2 --> P1["orders-7c9-xk2"] & P2["orders-7c9-b81"] & P3["…"]
    SS["StatefulSet pg"] --> S0["pg-0"] --> V0[("PVC data-pg-0")]
    SS --> S1["pg-1"] --> V1[("PVC data-pg-1")]
    CJ["CronJob"] --> J["Job 29501"] --> JP["pod, chạy tới khi thành công"]
    DS["DaemonSet"] --> N1["node 1: agent"] & N2["node 2: agent"]
```
**Chỗ ẩn dụ không còn đúng:** thủ môn dự bị biết chơi bóng. StatefulSet đưa áo số 0 và ngăn đồ của số 0; *cách chơi* (sao chép, bầu chính) là việc của phần mềm bên trong hoặc của operator.

## 3. Cơ chế bên trong

### 3.1 Deployment và ReplicaSet
Đổi `spec.template` → tạo ReplicaSet *mới*, tăng dần cái mới, giảm dần cái cũ. ReplicaSet cũ giữ lại với 0 bản: nhờ đó `rollout undo` chỉ là tăng lại cái cũ. `revisionHistoryLimit` mặc định 10.

Đổi `replicas` không tạo revision. Đổi ConfigMap *cũng không*: pod vẫn chạy cấu hình cũ. Đưa hash của ConfigMap vào annotation của template ([CTR-15](../15-helm/README.md), [CTR-16](../16-kustomize/README.md)).

### 3.2 Rollout bị kẹt xử lý thế nào?
Kẹt nghĩa là pod mới không Ready nên bản cũ không bị gỡ. Với `maxUnavailable: 0`, **khách không bị ảnh hưởng**: bạn có thời gian, đừng hoảng.

1. `kubectl rollout status deploy/orders`: chờ bao nhiêu?
2. `kubectl get rs`: ReplicaSet mới có bao nhiêu pod? 0 → quota/admission. Có → bước 3.
3. `kubectl describe pod <pod mới>` và `logs --previous`: `ImagePullBackOff`, `CrashLoopBackOff`, `Pending`, hay Running mà không Ready?
4. Quyết định: sửa nhanh được trong vài phút? Không → `kubectl rollout undo deploy/orders`.
5. Với GitOps: revert trong git, vì `undo` sẽ bị kéo lại.

`progressDeadlineSeconds` (mặc định 600) chỉ đặt điều kiện `Progressing=False`. **Không tự lùi.** Pipeline phải làm:
```bash
kubectl rollout status deploy/orders --timeout=5m || { kubectl rollout undo deploy/orders; exit 1; }
```
Bẫy: lùi mã không lùi migration, ConfigMap, hay Secret.

### 3.3 Khi nào cần StatefulSet?
Khi cần ít nhất một trong ba:
1. **Tên mạng ổn định:** `pg-0.pg.ns.svc` luôn trỏ về đúng thành viên đó (cần headless Service). Kafka, etcd, ZooKeeper cần.
2. **Ổ đĩa riêng, bám theo tên:** `volumeClaimTemplates` tạo PVC cho từng pod; pod 0 chết và sinh lại vẫn nhận đúng PVC của 0.
3. **Thứ tự:** khởi động 0 → 1 → 2, tắt ngược lại.

*Không* cần khi: app chỉ dùng cache trên đĩa (dùng `emptyDir`); dữ liệu nằm ở RDS/S3; "có một PVC dùng chung cho mọi pod" (Deployment + RWX được).

Hệ quả phải biết:
- **Tối đa một pod mỗi tên.** Node mất liên lạc: K8s *không* tạo `pg-0` nơi khác cho tới khi chắc cái cũ đã chết, để tránh hai bản cùng ghi. Nghĩa là node chết có thể cần người xử lý.
- Giảm số bản **không xóa PVC** (mặc định). An toàn, nhưng tiền ổ đĩa vẫn chạy.
- `volumeClaimTemplates` gần như bất biến: đổi cỡ ổ phải sửa từng PVC.
- Cập nhật từ số lớn về 0; `partition` cho phép làm canary.

**Có nên chạy DB trong K8s?** Có dịch vụ quản lý sẵn thì dùng nó. Tự chạy: dùng operator (CloudNativePG, Strimzi) chứ không tự viết StatefulSet cho production.

### 3.4 DaemonSet
Mỗi node khớp điều kiện một pod; node mới vào là có ngay. Dùng cho agent log, metric, CNI. Tính *chi phí nhân số node*: agent 200 MB × 50 node = 10 GB RAM.

### 3.5 Job và CronJob
```yaml
backoffLimit: 3                 # thử lại mấy lần
activeDeadlineSeconds: 3000     # quá thì giết
ttlSecondsAfterFinished: 86400  # tự dọn
```
Job đảm bảo *ít nhất một lần*: pod có thể chạy hai lần khi node mất liên lạc. Việc bên trong phải lũy đẳng ([DIST-10](../../../01-software-engineering/distributed-systems/10-delivery-semantics/README.md)).

CronJob, bốn trường hay quên:
- `concurrencyPolicy: Forbid`: lượt trước chưa xong thì bỏ lượt này. Mặc định là `Allow`: chạy chồng.
- `startingDeadlineSeconds`: trễ quá bao lâu thì bỏ. Không đặt mà lỡ hơn 100 lượt (controller dừng lâu) thì CronJob *ngừng lên lịch* và báo lỗi.
- `timeZone: "Asia/Ho_Chi_Minh"`: không đặt thì theo múi giờ của controller manager, thường là UTC.
- `successfulJobsHistoryLimit`/`failedJobsHistoryLimit`.

### 3.6 PodDisruptionBudget
`minAvailable: 2` hoặc `maxUnavailable: 1`: giới hạn số pod bị lấy đi *cố ý* (nâng cấp node). Không chống node chết. Đặt `minAvailable` bằng số bản thì không ai drain được node nào.

## 4. Code minh họa

### 4.1 Sai
```yaml
kind: Deployment                         # DB + rolling update = hai pod tranh một ổ
spec:
  replicas: 1
  template:
    spec:
      containers: [{ name: pg, image: postgres:latest }]   # latest: hôm nào đó nhảy phiên bản chính
```

### 4.2 Đúng: StatefulSet (để học, không phải production)
```yaml
apiVersion: v1
kind: Service
metadata: { name: pg }
spec:
  clusterIP: None                        # headless: cấp tên cho từng pod
  selector: { app: pg }
  ports: [{ name: pg, port: 5432 }]
---
apiVersion: apps/v1
kind: StatefulSet
metadata: { name: pg }
spec:
  serviceName: pg
  replicas: 1
  selector: { matchLabels: { app: pg } }
  template:
    metadata: { labels: { app: pg } }
    spec:
      terminationGracePeriodSeconds: 60  # đủ để PostgreSQL ghi checkpoint
      containers:
        - name: pg
          image: postgres:17.2
          env:
            - { name: PGDATA, value: /var/lib/postgresql/data/pgdata }   # tránh thư mục lost+found của ổ mới
            - name: POSTGRES_PASSWORD
              valueFrom: { secretKeyRef: { name: pg, key: password } }
          ports: [{ containerPort: 5432 }]
          readinessProbe:
            exec: { command: [pg_isready, -U, postgres] }
          resources:
            requests: { cpu: 250m, memory: 512Mi }
            limits: { memory: 512Mi }
          volumeMounts: [{ name: data, mountPath: /var/lib/postgresql/data }]
  volumeClaimTemplates:
    - metadata: { name: data }
      spec:
        accessModes: [ReadWriteOnce]
        resources: { requests: { storage: 5Gi } }
```

### 4.3 CronJob
```yaml
apiVersion: batch/v1
kind: CronJob
metadata: { name: reconcile }
spec:
  schedule: "5 * * * *"
  timeZone: "Asia/Ho_Chi_Minh"
  concurrencyPolicy: Forbid
  startingDeadlineSeconds: 600
  jobTemplate:
    spec:
      backoffLimit: 2
      activeDeadlineSeconds: 3300
      ttlSecondsAfterFinished: 86400
      template:
        spec:
          restartPolicy: Never           # giữ lại pod hỏng để xem log
          containers:
            - name: reconcile
              image: ghcr.io/acme/reconcile:2.1.0
              args: ["--window=previous-hour"]
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `Forbid` + deadline 55 phút | không đối soát trùng | lượt treo tự chết trước lượt sau |
| Tham số là *khoảng thời gian* | chạy lại một giờ bất kỳ khi cần | lũy đẳng theo cửa sổ, không theo "bây giờ" |
| Headless Service | client tìm đúng primary | DNS trả IP pod, không qua VIP |

### 4.4 Legacy corner
App cũ giữ session trong bộ nhớ: Deployment sẽ rơi người dùng khi rollout. StatefulSet không chữa được (pod vẫn khởi động lại). Đưa session ra Redis; tạm thời dùng sticky session và deploy ngoài giờ. App bắt buộc một bản duy nhất: Deployment với `strategy: Recreate`, chấp nhận gián đoạn, tốt hơn hai bản chạy cùng.

## 5. Quan sát & đo đạc
```bash
kubectl rollout history deploy/orders
kubectl get job --sort-by=.metadata.creationTimestamp
kubectl get pvc -l app=pg
```
Cảnh báo: `kube_deployment_status_condition{condition="Progressing",status="false"}`; Job thất bại; CronJob *không chạy* quá hai chu kỳ (`kube_cronjob_status_last_successful_time`). Cái cuối hay bị thiếu nhất: việc không xảy ra thì không sinh lỗi.

## 6. Trade-offs & khi nào KHÔNG dùng
CronJob so với `@Scheduled` + khóa phân tán: CronJob tách tài nguyên, thấy được lịch sử; `@Scheduled` nhanh hơn, không phải khởi động JVM mỗi lượt. Lịch dưới 5 phút: dùng `@Scheduled`. Luồng nhiều bước phụ thuộc: Argo Workflows/Airflow.

## 7. Cạm bẫy production
1. **DB trên Deployment** với RollingUpdate.
2. **Selector trùng** giữa hai Deployment → chúng giành pod của nhau; selector lại bất biến.
3. **Xóa StatefulSet rồi tưởng dữ liệu đã xóa**, hoặc xóa namespace và *mất luôn* PVC.
4. **CronJob mặc định `Allow`.**
5. **Job không có deadline** → treo ba tuần, giữ tài nguyên.
6. **PDB chặn drain** → không vá được node.

## 8. Liên hệ thực tế công việc
- Danh sách job đêm ở chỗ bạn: cái nào chạy chồng được mà không ai biết? Cái nào không chạy cũng không ai biết?

## 9. Self-check — Explain-back
1. Ba điều StatefulSet cho mà Deployment không?
2. Vì sao node chết thì pod StatefulSet không tự sang node khác?
3. Rollout kẹt: khách có bị ảnh hưởng không, tùy vào gì?
4. Bốn trường CronJob hay quên?
5. PDB chống được gì, không chống được gì?

## 10. Cheatsheet 1 trang
- Thay được → Deployment. Có tên/ổ riêng → StatefulSet. Mỗi node → DaemonSet. Chạy xong → Job.
- `rollout status || rollout undo`.
- CronJob: `Forbid`, deadline, `timeZone`, cảnh báo "không chạy".
- DB production: dịch vụ quản lý sẵn hoặc operator.

## 11. Tài liệu tham khảo
- Kubernetes: [Deployments](https://kubernetes.io/docs/concepts/workloads/controllers/deployment/) · [StatefulSets](https://kubernetes.io/docs/concepts/workloads/controllers/statefulset/) · [CronJob](https://kubernetes.io/docs/concepts/workloads/controllers/cron-jobs/) · [Disruptions](https://kubernetes.io/docs/concepts/workloads/pods/disruptions/).
- [CloudNativePG](https://cloudnative-pg.io/documentation/current/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CTR-10](../10-requests-limits-qos/README.md)
