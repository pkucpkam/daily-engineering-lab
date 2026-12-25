---
id: CTR-07
title: "Kiến trúc Kubernetes"
domain: 02-devops-and-cloud/containers-k8s
phase: Y2Q3
kind: lesson
status: draft
prerequisites: [CTR-06]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CTR-07 · Kiến trúc Kubernetes

> **TL;DR** — Kubernetes là một cơ sở dữ liệu chứa *điều bạn muốn*, cộng nhiều vòng lặp nhỏ liên tục kéo thực tế về phía đó.
> - Mọi thứ đi qua **API server**; chỉ nó nói chuyện với **etcd**. Các thành phần khác không ra lệnh cho nhau, chúng *theo dõi* API server.
> - `kubectl apply` trả về "created" nghĩa là **đã ghi ý muốn**, chưa phải "đã chạy".
> - etcd hoặc control plane chết: pod đang chạy *vẫn chạy*, nhưng không gì được sửa, thay, hay mở rộng.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-06](../06-docker-compose-dev/README.md) |

**Phạm vi bắt buộc**
- API server, etcd, scheduler, controller manager, kubelet, kube-proxy
- reconciliation loop
- declarative

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Điều gì xảy ra từ kubectl apply đến khi container chạy? → §3.3
- etcd chết thì cluster còn chạy không? → §3.5

**Ý tưởng lab / demo**
- Dựng cluster bằng kind/k3d, quan sát sự kiện khi apply Deployment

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
| 1 (60') | §1–§3.3 | E1, E2, E3 | kể lại được đường đi của một `kubectl apply`, đủ 8 bước |
| 2 (45') | §3.4–§6 | E4, E5 | dự đoán đúng: thành phần X chết thì cái gì ngừng, cái gì vẫn chạy |
| 3 (60') | §7–§10 | [lab/](./lab/README.md), E6–E8 | tự tắt từng thành phần và đối chiếu với dự đoán |

**Hướng tiếp cận:** đừng học thuộc danh sách thành phần. Với mỗi thành phần, hỏi: *nó theo dõi loại object nào, và nó ghi gì?* Trả lời được là hiểu.

## 1. Vấn đề: tại sao phải biết cái này?

Deployment báo "created", mười phút sau vẫn không có pod. Lỗi ở đâu: scheduler, kubelet, quota, hay registry? Người biết kiến trúc hỏi đúng một câu: *object nào đã có, object nào chưa?* Có ReplicaSet mà không có Pod → controller manager hoặc quota. Có Pod mà chưa có node → scheduler. Có node mà chưa chạy → kubelet.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** một bảng công việc chung trong văn phòng. Không ai giao việc trực tiếp cho ai. Mỗi người nhìn cột của mình, thấy thẻ mới thì làm rồi cập nhật thẻ; người kế tiếp nhìn thấy cập nhật đó và làm phần của họ.

```mermaid
flowchart TB
    K["kubectl / CI / Argo CD"] -->|HTTPS| API["API server<br/>xác thực, phân quyền, kiểm tra"]
    API <--> E[("etcd")]
    CM["controller manager"] <-->|watch| API
    S["scheduler"] <-->|watch| API
    subgraph N["mỗi node"]
      KL["kubelet"] --> CR["containerd"] --> P["pod"]
      KP["kube-proxy / CNI"]
    end
    KL <-->|watch| API
    KP <-->|watch| API
```
**Chỗ ẩn dụ không còn đúng:** người nhìn bảng có thể quên thẻ đã đọc. Controller không dựa vào việc *thấy thay đổi*, mà định kỳ so lại toàn bộ: bỏ lỡ một sự kiện thì vòng sau vẫn sửa.

## 3. Cơ chế bên trong

### 3.1 Vai từng thành phần
| Thành phần | Theo dõi | Ghi ra |
| :--- | :--- | :--- |
| API server | — | mọi thứ vào etcd, sau khi xác thực → phân quyền → admission |
| etcd | — | kho key-value nhất quán, Raft ([DIST-06](../../../01-software-engineering/distributed-systems/06-raft-consensus/README.md)) |
| controller manager | Deployment, ReplicaSet, Job, Node… | object con: ReplicaSet, Pod |
| scheduler | Pod chưa có `nodeName` | `nodeName` |
| kubelet | Pod có `nodeName` là node của mình | trạng thái pod, node |
| kube-proxy | Service, EndpointSlice | luật iptables/nftables/IPVS trên node |
| CNI plugin | (kubelet gọi khi tạo pod) | card mạng, IP cho pod |

Scheduler **không** chạy container; nó chỉ điền một trường. Đó là ví dụ rõ nhất của thiết kế này.

### 3.2 Khai báo và vòng lặp điều hòa
```text
lặp mãi:
    mong muốn = đọc spec
    thực tế   = quan sát
    nếu khác  → làm MỘT bước nhỏ về phía mong muốn
    ghi status
```
Hệ quả thực tế:
- Xóa một pod của Deployment: nó sinh lại, vì *mong muốn* chưa đổi. Muốn bỏ thì sửa mong muốn.
- Mạng đứt giữa chừng: vòng sau làm tiếp, không cần "chạy lại từ đầu".
- Hệ **đạt tới** trạng thái, không *ở ngay* trạng thái. Mọi script phải chờ: `kubectl rollout status`, `kubectl wait`.

Đây là lý do `kubectl create`/`scale` bằng tay dở hơn file YAML trong git: lệnh mô tả *hành động*, file mô tả *kết quả*.

### 3.3 Điều gì xảy ra từ `kubectl apply` đến khi container chạy?
1. `kubectl` gửi manifest tới API server qua HTTPS.
2. API server: **xác thực** (bạn là ai), **phân quyền** RBAC (được làm không), **admission** (sửa mặc định, kiểm chính sách, quota), kiểm schema.
3. Ghi Deployment vào etcd. `kubectl` in "created" **tại đây**.
4. Deployment controller thấy Deployment mới → tạo ReplicaSet.
5. ReplicaSet controller thấy thiếu 3 pod → tạo 3 Pod, `nodeName` trống. Pod `Pending`.
6. Scheduler: *lọc* node đủ tài nguyên và thỏa ràng buộc, *chấm điểm*, ghi `nodeName`.
7. Kubelet trên node đó: gọi CNI tạo mạng, gắn volume, bảo containerd kéo image, chạy init container rồi container chính.
8. Readiness đạt → EndpointSlice có thêm IP pod → kube-proxy cập nhật luật → pod nhận traffic.

Mỗi bước để lại dấu vết ở `kubectl get events`. Bước nào thiếu dấu vết là chỗ kẹt.

### 3.4 API server là trung tâm
Mọi thành phần dùng cùng API với bạn; không có cửa sau. Vì vậy RBAC áp dụng cho cả controller, và bạn viết được controller riêng ngang hàng với cái có sẵn ([CTR-19](../19-operators-crd/README.md)).

**Khóa lạc quan:** mỗi object có `resourceVersion`. Hai bên cùng sửa: bên sau nhận 409 Conflict, đọc lại, thử lại ([giống `@Version` của JPA](../../../01-software-engineering/database/10-isolation-levels-anomalies/README.md)).

**Server-side apply** ghi lại *ai quản lý trường nào*. HPA quản `replicas`; nếu file của bạn cũng ghi `replicas: 3`, mỗi lần apply sẽ kéo số bản về 3. Bỏ trường đó khỏi file khi dùng HPA.

### 3.5 etcd chết thì cluster còn chạy không?
**Ứng dụng: có.** Container đang chạy không phụ thuộc etcd; kube-proxy giữ luật mạng đã cài; kubelet vẫn khởi động lại container chết *trên chính node đó*.

**Quản trị: không.**

| Thứ hỏng | Vẫn chạy | Ngừng |
| :--- | :--- | :--- |
| etcd mất đa số (2/3 chết) | pod, traffic nội bộ | mọi thao tác ghi: deploy, scale, thay pod mất |
| API server | như trên | kubectl, mọi controller |
| scheduler | mọi thứ có sẵn | pod *mới* kẹt `Pending` |
| controller manager | mọi thứ có sẵn | pod mất không được tạo lại; endpoint không cập nhật |
| kubelet của 1 node | container trên node đó | ~40 giây sau node `NotReady`; ~5 phút sau pod bị dời đi |
| kube-proxy trên 1 node | luật cũ | luật không cập nhật: gọi vào pod đã chết |

Nguy hiểm thật là *cộng dồn*: control plane chết một giờ không ai thấy, rồi một node chết, và không có gì thay thế.

etcd **mất dữ liệu** thì khác hẳn: cluster quên mọi thứ từng được khai báo. Cần snapshot định kỳ, hoặc GitOps để dựng lại từ git ([CICD-11](../../ci-cd-pipelines/11-gitops-argocd/README.md)). Dùng EKS/GKE: nhà cung cấp lo etcd; dữ liệu trong PV vẫn là phần của bạn.

### 3.6 Khi node chết
Kubelet gửi nhịp tim (Lease) mỗi 10 giây. Mất ~40 giây: `NotReady`. Pod chịu được 300 giây mặc định (`tolerationSeconds`) rồi mới bị đuổi và tạo lại nơi khác. Tức là *hơn 5 phút* thiếu một bản. Chạy ≥ 2 bản trên node khác nhau mới là câu trả lời, không phải chỉnh số giây.

## 4. Code minh họa

### 4.1 Sai
```bash
kubectl run web --image=nginx            # pod trần: node chết là mất, không ai tạo lại
kubectl scale deploy/orders --replicas=8 # không ai biết vì sao là 8; lần apply sau trở về 3
kubectl apply -f . && ./smoke-test.sh    # "created" chưa phải "đang chạy"
```

### 4.2 Đúng
```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: orders
  labels: { app.kubernetes.io/name: orders }
spec:
  replicas: 3
  selector:
    matchLabels: { app.kubernetes.io/name: orders }
  template:
    metadata:
      labels: { app.kubernetes.io/name: orders }
    spec:
      topologySpreadConstraints:
        - maxSkew: 1
          topologyKey: kubernetes.io/hostname
          whenUnsatisfiable: ScheduleAnyway
          labelSelector:
            matchLabels: { app.kubernetes.io/name: orders }
      containers:
        - name: app
          image: ghcr.io/acme/orders:1.4.2
          ports: [{ containerPort: 8080 }]
          resources:
            requests: { cpu: 250m, memory: 512Mi }
            limits: { memory: 512Mi }
```
```bash
kubectl diff -f orders.yaml                                  # xem trước, như terraform plan
kubectl apply --server-side -f orders.yaml
kubectl rollout status deploy/orders --timeout=180s          # chờ THẬT, hỏng thì mã thoát khác 0
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| 3 bản, trải trên các node | một máy chết, khách không biết | phục hồi pod mất hơn 5 phút |
| `rollout status` trong pipeline | CI xanh nghĩa là đang chạy | apply chỉ ghi ý muốn |
| Không dùng `latest` | biết chính xác bản nào đang chạy | tag di động phá tính khai báo |

### 4.3 Legacy corner
JBoss trên VM: "deploy" là copy file và khởi động lại, trạng thái nằm trong đầu người vận hành. Chuyển sang tư duy khai báo *trước khi* có Kubernetes: Ansible ([IAC-06](../../iac-terraform/06-ansible-fundamentals/README.md)) cũng mô tả trạng thái, chỉ khác là nó chạy khi có người bấm, còn controller chạy mãi.

## 5. Quan sát & đo đạc
```bash
kubectl get events --sort-by=.lastTimestamp -w
kubectl get deploy,rs,pod -o wide              # chuỗi cha–con: đứt ở đâu là kẹt ở đó
kubectl get --raw='/readyz?verbose'            # sức khỏe API server, gồm etcd
kubectl explain deployment.spec.strategy       # tài liệu đúng phiên bản cluster của bạn
```
Metric control plane: độ trễ API server, độ trễ ghi WAL của etcd (đĩa chậm làm cả cluster chậm), số pod `Pending`.

## 6. Trade-offs & khi nào KHÔNG dùng
Kubernetes đáng giá khi có nhiều service, nhiều đội, cần triển khai và phục hồi đồng nhất. Không đáng khi: 1–3 service và một đội nhỏ (Compose trên một máy, ECS/Fargate, Cloud Run rẻ công hơn); không có ai trực; ứng dụng có trạng thái nặng mà chưa có kinh nghiệm.

Tự dựng cluster chỉ để học. Production: dùng bản quản lý sẵn trừ khi có lý do pháp lý.

## 7. Cạm bẫy production
1. **Sửa bằng `kubectl edit`** → lần apply sau ghi đè; không ai biết.
2. **Hai thứ cùng quản một trường** (HPA và file; hai controller) → giằng co.
3. **Tin rằng "K8s tự phục hồi" với 1 bản chạy** → hơn 5 phút chết.
4. **CRD hoặc webhook admission hỏng** → chặn *mọi* lần tạo pod trong cluster. Đặt `failurePolicy` có suy nghĩ, loại trừ `kube-system`.
5. **Nâng cấp bỏ qua API đã bị gỡ** → apply lỗi. Kiểm bằng `kubectl api-versions` và ghi chú phát hành.

## 8. Liên hệ thực tế công việc
- Lấy một lần "deploy xong mà không chạy" gần đây. Nó đứt ở bước nào trong tám bước?

## 9. Self-check — Explain-back
1. Tám bước từ apply tới nhận traffic?
2. Vì sao scheduler chết mà khách không biết ngay?
3. Vòng lặp điều hòa khác chuỗi lệnh ở điểm nào?
4. etcd mất đa số khác etcd mất dữ liệu ra sao?
5. Node chết: mất bao lâu để pod chạy lại, vì sao?

## 10. Cheatsheet 1 trang
- `apply` = ghi ý muốn; `rollout status` = chờ thực tế.
- Deployment → ReplicaSet → Pod → node → container → endpoint.
- Chỉ API server chạm etcd; mọi thứ khác watch.
- Kẹt: `get events`, `describe`, tìm mắt xích thiếu.

## 11. Tài liệu tham khảo
- Kubernetes docs: [Components](https://kubernetes.io/docs/concepts/overview/components/) · [Controllers](https://kubernetes.io/docs/concepts/architecture/controller/) · [Nodes](https://kubernetes.io/docs/concepts/architecture/nodes/) · [Server-Side Apply](https://kubernetes.io/docs/reference/using-api/server-side-apply/).
- Kelsey Hightower, [Kubernetes The Hard Way](https://github.com/kelseyhightower/kubernetes-the-hard-way).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CTR-08](../08-pod-lifecycle-probes/README.md)
