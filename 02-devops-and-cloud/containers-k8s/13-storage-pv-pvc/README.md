---
id: CTR-13
title: "Storage: PV, PVC, StorageClass"
domain: 02-devops-and-cloud/containers-k8s
phase: Y2Q3
kind: lesson
status: draft
prerequisites: [CTR-12]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CTR-13 · Storage: PV, PVC, StorageClass

> **TL;DR** — Ổ đĩa container mất khi pod mất. **PVC** là đơn xin ổ, **PV** là ổ thật, **StorageClass** là cách cấp ổ tự động.
> - Dữ liệu còn hay mất khi xóa PVC do **reclaim policy** quyết định. Mặc định của cấp phát động là `Delete`: *mất*.
> - Ổ khối (EBS) là `ReadWriteOnce`: một node một lúc, và nằm trong *một* AZ.
> - `ReadWriteMany` cần hệ tệp mạng (EFS, NFS, CephFS). Thường câu trả lời đúng hơn là S3.
> - PV không phải backup. Có snapshot *đã thử phục hồi* mới là backup.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-12](../12-networkpolicy/README.md) |

**Phạm vi bắt buộc**
- static vs dynamic provisioning
- access modes
- reclaim policy
- volume trong StatefulSet

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Xóa PVC thì dữ liệu còn không? → §3.3
- ReadWriteMany cần storage gì? → §3.4

**Ý tưởng lab / demo**
- PVC cho PostgreSQL, xóa pod và kiểm chứng dữ liệu còn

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
| 1 (60') | §1–§3.4 | E1, E2, E3 | nói được dữ liệu còn hay mất cho 5 thao tác xóa |
| 2 (45') | §3.5–§6 | E4, E5 | gỡ được một PVC `Pending` và một pod kẹt gắn ổ |
| 3 (60') | §7–§10 | [lab/](./lab/README.md), E6–E8 | xóa pod còn dữ liệu, xóa PVC rồi cứu lại từ PV `Retain` |

**Hướng tiếp cận:** với mỗi loại lưu trữ, hỏi: *cái gì chết thì dữ liệu chết theo?* Container, pod, node, AZ, hay một lệnh `kubectl delete`.

## 1. Vấn đề: tại sao phải biết cái này?

Dọn dẹp môi trường: `kubectl delete ns staging-old`. Trong đó có một PostgreSQL "tạm" mà đội khác vẫn dùng. Namespace xóa → PVC xóa → PV xóa → ổ EBS xóa. Không có hộp thoại xác nhận, không có thùng rác.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** thuê kho. *StorageClass* là bảng giá các loại kho. *PVC* là hợp đồng thuê. *PV* là căn kho cụ thể. *Reclaim policy* là điều khoản khi chấm dứt hợp đồng: dọn sạch, hay khóa lại chờ người đến lấy đồ.

```mermaid
flowchart LR
    P["pod pg-0"] -->|dùng| C["PVC data-pg-0<br/>5Gi, RWO, gp3"]
    C <-->|bound 1–1| V["PV pvc-8f2…"]
    V --> E[("ổ EBS vol-0a1…<br/>AZ 1a")]
    SC["StorageClass gp3<br/>provisioner: ebs.csi.aws.com"] -.->|tạo tự động| V
```
**Chỗ ẩn dụ không còn đúng:** chủ kho gọi điện trước khi vứt đồ. Kubernetes thực hiện điều khoản ngay khi bạn xóa hợp đồng, kể cả khi bạn xóa *cả tòa nhà* (namespace) và không để ý trong đó có hợp đồng.

## 3. Cơ chế bên trong

### 3.1 Các mức sống
| Nơi ghi | Mất khi |
| :--- | :--- |
| lớp ghi của container | container chạy lại |
| `emptyDir` | pod bị xóa (container restart thì còn) |
| `hostPath` | pod sang node khác; và là lỗ hổng bảo mật |
| PVC ổ khối (EBS) | PVC bị xóa với `Delete`; AZ mất |
| PVC hệ tệp mạng (EFS) | xóa hệ tệp |
| S3 | xóa object (có versioning thì cứu được) |

### 3.2 Cấp phát tĩnh và động
**Tĩnh:** quản trị viên tạo sẵn PV; PVC được ghép với PV đủ cỡ và khớp chế độ. Dùng cho ổ có sẵn dữ liệu, NFS cũ.
**Động:** PVC nêu `storageClassName`; driver **CSI** tạo ổ thật và PV. Đây là cách thông thường.

`volumeBindingMode`:
- `Immediate`: tạo ổ ngay, có thể ở AZ 1a, rồi pod chỉ chạy được ở 1b → kẹt.
- `WaitForFirstConsumer`: chờ biết pod nằm đâu mới tạo ổ. **Nên dùng.** Hệ quả: PVC đứng `Pending` khi chưa có pod nào dùng là *bình thường*.

### 3.3 Xóa PVC thì dữ liệu còn không?
Tùy `persistentVolumeReclaimPolicy` **của PV** (chép từ StorageClass lúc tạo):

| Policy | Xóa PVC xong |
| :--- | :--- |
| `Delete` (mặc định của cấp phát động) | PV và ổ thật bị xóa. **Mất.** |
| `Retain` | PV thành `Released`, ổ còn nguyên. Không tự dùng lại được: phải gỡ `claimRef` |

Ba điều hay nhầm:
- PVC đang có pod dùng: bị đánh dấu `Terminating` nhưng *chưa* xóa (finalizer `pvc-protection`), chờ pod nhả.
- Xóa **StatefulSet** không xóa PVC (mặc định). Xóa **namespace** thì có.
- Sửa StorageClass không đổi các PV đã có. Đổi PV đang chạy: `kubectl patch pv X -p '{"spec":{"persistentVolumeReclaimPolicy":"Retain"}}'`.

Production có dữ liệu thật: StorageClass riêng với `Retain`, RBAC không cho xóa PVC, và snapshot tự động.

### 3.4 ReadWriteMany cần storage gì?
| Chế độ | Nghĩa | Hỗ trợ |
| :--- | :--- | :--- |
| `ReadWriteOnce` | một **node** đọc ghi (nhiều pod cùng node vẫn được) | EBS, đĩa cloud, local |
| `ReadWriteOncePod` | đúng một **pod** | CSI mới |
| `ReadOnlyMany` | nhiều node chỉ đọc | NFS, EFS, một số đĩa |
| `ReadWriteMany` | nhiều node đọc ghi | hệ tệp **mạng**: EFS, NFS, CephFS, Azure Files |

Ổ khối không làm được RWX vì mỗi máy có cache riêng của hệ tệp ext4/xfs: hai máy cùng ghi là hỏng cấu trúc. Hệ tệp mạng có server điều phối.

Cái giá của RWX: latency vài ms mỗi thao tác thay vì dưới 1 ms; thư mục nhiều file nhỏ rất chậm; khóa file có hành vi khác. **Đừng chạy DB trên NFS/EFS.**

Trước khi chọn RWX, hỏi *vì sao nhiều pod cần chung thư mục*. File người dùng tải lên → S3 ([AWS-05](../../aws-cloud/05-s3/README.md)). Session → Redis. Cấu hình → ConfigMap. Còn lại (phần mềm cũ bắt buộc đường dẫn file) → RWX hợp lý.

### 3.5 AZ và gắn ổ
EBS nằm trong một AZ. Node ở 1a chết, node còn lại ở 1b: pod `Pending` với `volume node affinity conflict`. Vì vậy DB nhiều AZ phải *sao chép dữ liệu ở tầng DB*, mỗi bản một ổ, không phải dời một ổ.

Node mất liên lạc: ổ vẫn "đang gắn" ở node cũ. K8s không tự tháo ngay vì có thể node còn sống và đang ghi. Lỗi `Multi-Attach error`. Khi *chắc chắn* node đã tắt: đánh dấu taint `node.kubernetes.io/out-of-service` để ép tháo.

### 3.6 Mở rộng và snapshot
`allowVolumeExpansion: true`: sửa PVC lên cỡ lớn hơn, thường không cần dừng pod. **Không thu nhỏ được.**

`VolumeSnapshot` chụp ở tầng ổ: *nhất quán khi mất điện* (DB phục hồi bằng WAL khi khởi động), không phải nhất quán ở mức ứng dụng. Với DB, ưu tiên backup của chính DB (WAL archiving, `pg_basebackup`) để phục hồi về một thời điểm.

## 4. Code minh họa

### 4.1 Sai
```yaml
spec:
  replicas: 3
  template:
    spec:
      containers: [{ name: app, volumeMounts: [{ name: up, mountPath: /uploads }] }]
      volumes: [{ name: up, persistentVolumeClaim: { claimName: uploads } }]   # RWO: pod ở node khác kẹt ContainerCreating
```

### 4.2 Đúng: StorageClass cho dữ liệu quan trọng
```yaml
apiVersion: storage.k8s.io/v1
kind: StorageClass
metadata: { name: gp3-retain }
provisioner: ebs.csi.aws.com
parameters: { type: gp3, encrypted: "true" }
reclaimPolicy: Retain
allowVolumeExpansion: true
volumeBindingMode: WaitForFirstConsumer
---
apiVersion: v1
kind: PersistentVolumeClaim
metadata: { name: reports }
spec:
  storageClassName: gp3-retain
  accessModes: [ReadWriteOncePod]
  resources: { requests: { storage: 20Gi } }
```

### 4.3 Cứu dữ liệu sau khi lỡ xóa PVC (PV là `Retain`)
```bash
kubectl get pv | grep Released
kubectl patch pv pvc-8f2… --type json -p '[{"op":"remove","path":"/spec/claimRef"}]'   # Released → Available
```
```yaml
# PVC mới, chỉ đích danh PV
spec:
  storageClassName: gp3-retain
  volumeName: pvc-8f2…
  accessModes: [ReadWriteOncePod]
  resources: { requests: { storage: 20Gi } }
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `Retain` cho dữ liệu khách | một lệnh nhầm không thành mất dữ liệu | ổ sống độc lập với PVC |
| `WaitForFirstConsumer` | deploy không kẹt vì khác AZ | ổ tạo đúng nơi pod nằm |
| File tải lên để S3 | mở rộng app không vướng ổ đĩa | pod trở lại không trạng thái |

### 4.4 Legacy corner
App cũ ghi file vào `D:\reports` và đội khác đọc qua thư mục chia sẻ: PV tĩnh kiểu NFS trỏ tới server cũ, app vào cluster mà không sửa code. Sau đó đổi dần sang S3. App ghi log ra file: `emptyDir` + sidecar đọc và đẩy ra stdout.

## 5. Quan sát & đo đạc
```bash
kubectl get pvc,pv -A
kubectl describe pvc X            # Events: vì sao Pending
```
Cảnh báo: `kubelet_volume_stats_available_bytes / kubelet_volume_stats_capacity_bytes < 0.15` (DB hết đĩa là dừng hẳn); PV ở trạng thái `Released` (tiền trả cho ổ không ai dùng). Và một lịch *thử phục hồi* backup hằng tháng.

## 6. Trade-offs & khi nào KHÔNG dùng
- DB: dịch vụ quản lý sẵn trước. Tự chạy thì dùng operator có backup.
- **Local PV** (NVMe trên node): nhanh nhất, mất khi node mất; hợp cho hệ tự sao chép như Kafka, Elasticsearch.
- `Retain` tích lũy ổ mồ côi: cần dọn định kỳ *có xem trước*.

## 7. Cạm bẫy production
1. **`Delete` mặc định** cho dữ liệu thật.
2. **RWO + nhiều bản + nhiều node.** Chạy tốt ở kind một node, hỏng ở production.
3. **Rolling update pod có RWO:** pod mới chờ ổ, pod cũ chờ pod mới Ready → khóa chết. Dùng `Recreate` hoặc StatefulSet.
4. **`fsGroup` với ổ hàng triệu file** → mỗi lần gắn đổi quyền từng file, mất nhiều phút. Đặt `fsGroupChangePolicy: OnRootMismatch`.
5. **Backup chưa từng phục hồi.**

## 8. Liên hệ thực tế công việc
- Liệt kê nơi hệ của bạn ghi file ra đĩa. Mỗi chỗ: mất máy thì mất gì, ai biết cách lấy lại?

## 9. Self-check — Explain-back
1. PVC, PV, StorageClass: ai tạo ra ai?
2. Hai policy, và cái nào mặc định?
3. Vì sao EBS không có RWX?
4. Vì sao PVC `Pending` có thể là bình thường?
5. Snapshot ổ đĩa khác backup DB ở điểm nào?

## 10. Cheatsheet 1 trang
- `Retain` + `WaitForFirstConsumer` + mã hóa cho dữ liệu thật.
- RWO = một node. RWX = hệ tệp mạng, cân nhắc S3 trước.
- Xóa namespace = xóa PVC.
- Mở rộng được, thu nhỏ không.
- Cứu: gỡ `claimRef`, PVC mới có `volumeName`.

## 11. Tài liệu tham khảo
- Kubernetes: [Persistent Volumes](https://kubernetes.io/docs/concepts/storage/persistent-volumes/) · [Storage Classes](https://kubernetes.io/docs/concepts/storage/storage-classes/) · [Volume Snapshots](https://kubernetes.io/docs/concepts/storage/volume-snapshots/) · [Non-graceful node shutdown](https://kubernetes.io/docs/concepts/cluster-administration/node-shutdown/#non-graceful-node-shutdown).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CTR-14](../14-config-secrets-rbac/README.md)
