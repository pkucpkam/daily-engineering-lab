---
id: CTR-16
title: "Kustomize"
domain: 02-devops-and-cloud/containers-k8s
phase: Y2Q3
kind: lesson
status: draft
prerequisites: [CTR-15]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CTR-16 · Kustomize

> **TL;DR** — Kustomize không có biến, không có `if`. Bạn viết YAML thật (**base**), rồi mỗi môi trường ghi *phần khác* (**overlay**).
> - Base phải `kubectl apply` được một mình.
> - **Generator** tạo ConfigMap có hash trong tên: đổi nội dung → tên mới → tự rollout, rollback được.
> - Patch lớn hơn base là dấu hiệu base sai.
> - Ghép với Helm: Helm render chart của người khác, Kustomize vá phần chart không cho chỉnh.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-15](../15-helm/README.md) |

**Phạm vi bắt buộc**
- base/overlay
- patches
- generators
- so với Helm

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Khi nào kết hợp Helm + Kustomize? → §3.5
- Overlay cho 3 môi trường tổ chức ra sao? → §3.4

**Ý tưởng lab / demo**
- Cùng app đó viết bằng Kustomize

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
| 1 (45') | §1–§3.4 | E1, E2, E3 | đoán đúng kết quả của một overlay không cần chạy |
| 2 (30') | §3.5–§6 | E4, E5 | chọn đúng loại patch cho ba tình huống |
| 3 (60') | §7–§10 | [lab/](./lab/README.md), E6–E8 | cùng app của CTR-15, viết lại, so được hai cách |

**Hướng tiếp cận:** `kubectl kustomize <thư mục>` sau *mỗi* thay đổi nhỏ và đọc kết quả. Công cụ này không có gì ẩn: đầu ra là toàn bộ sự thật.

## 1. Vấn đề: tại sao phải biết cái này?

Ba thư mục `dev/ staging/ prod/`, chép từ nhau hai năm trước. Hôm nay `diff` ra 140 dòng. Dòng nào khác *có chủ đích*, dòng nào là ai đó quên chép? Không ai biết.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** ảnh gốc và các lớp phim trong đặt chồng lên. Ảnh gốc không bao giờ bị vẽ lên; mỗi lớp chỉ có vài nét khác.

```mermaid
flowchart TB
    B["base/<br/>deployment, service — YAML thật"]
    B --> D["overlays/dev<br/>1 bản"]
    B --> S["overlays/staging<br/>2 bản"]
    B --> P["overlays/prod<br/>HPA, nhiều RAM"]
    C["components/debug<br/>bật khi cần"] -.-> D
    C -.-> S
```
**Chỗ ẩn dụ không còn đúng:** xê dịch ảnh gốc thì lớp phim vẫn đặt được. Đổi *tên* container trong base thì patch của overlay không khớp: có loại báo lỗi, có loại lặng lẽ thêm một container thứ hai.

## 3. Cơ chế bên trong

### 3.1 kustomization.yaml
Liệt kê `resources` (file hoặc thư mục khác), rồi các phép biến đổi áp lần lượt: `namespace`, `namePrefix`, `labels`, `images`, `replicas`, `patches`, và các generator. Kết quả là một luồng YAML. Không trạng thái, không release, không biết cluster có gì.

### 3.2 Hai loại patch
**Strategic merge:** viết một mảnh YAML giống tài liệu gốc. Kubernetes biết `containers` ghép theo `name`, nên chỉ ghi phần khác. Dễ đọc, dùng mặc định.
```yaml
- patch: |
    apiVersion: apps/v1
    kind: Deployment
    metadata: { name: orders }
    spec:
      template:
        spec:
          containers:
            - name: app
              resources: { limits: { memory: 1Gi } }
```
**JSON 6902:** thao tác theo đường dẫn (`op: replace, path: /spec/template/spec/containers/0/args/1`). Dùng khi cần xóa, sửa phần tử danh sách theo vị trí, hoặc nhắm nhiều tài nguyên bằng `target`.

CRD không có thông tin ghép danh sách: strategic merge *thay cả* danh sách.

Muốn xóa trong strategic merge: `$patch: delete` ở phần tử, hoặc đặt trường thành `null`.

### 3.3 Generator
```yaml
configMapGenerator:
  - name: orders-config
    files: [application.yml]
```
Sinh ra `orders-config-7k2f9h` và *tự sửa mọi tham chiếu* tới `orders-config`. Đổi file → tên mới → template đổi → rollout; ReplicaSet cũ vẫn trỏ ConfigMap cũ nên `rollout undo` trả lại cả cấu hình. Cái giá: ConfigMap cũ tích lại, cần dọn (Argo CD prune, hoặc `kubectl apply --prune` có cẩn thận).

`secretGenerator` đọc từ file: file đó **không** được vào git. Dùng với SOPS hoặc thay bằng ExternalSecret.

### 3.4 Overlay cho 3 môi trường tổ chức ra sao?
```text
deploy/orders/
├── base/
│   ├── kustomization.yaml
│   ├── deployment.yaml          # giá trị an toàn, giống production nhất có thể
│   ├── service.yaml
│   └── application.yml
├── components/
│   └── debug/                   # tùy chọn bật/tắt, không thuộc môi trường nào
└── overlays/
    ├── dev/        { kustomization.yaml }
    ├── staging/    { kustomization.yaml }
    └── prod/       { kustomization.yaml, hpa.yaml, pdb.yaml }
```
Quy tắc:
1. **Base nghiêng về prod.** Thứ chỉ dev cần (giảm bản, bật debug) nằm ở dev. Quên thêm overlay thì sai về phía an toàn.
2. Không chuỗi `dev → staging → prod` kế thừa nhau: đổi dev sẽ chạm prod. Tất cả cùng trỏ base.
3. Phần dùng chung bởi *một số* môi trường: `components`.
4. Mỗi overlay đọc hết trong một phút. Nếu không, chuyển phần chung xuống base.
5. Tag image: chỉ một dòng `images.newTag` cho mỗi overlay; đó là dòng pipeline sửa khi promote.

### 3.5 Khi nào kết hợp Helm + Kustomize?
Khi dùng **chart của người khác** và cần sửa thứ `values.yaml` không cho chỉnh: thêm `priorityClassName`, nhãn công ty, xóa một Service thừa. Không fork chart.

Ba cách:
- `helmCharts:` trong kustomization, chạy với `kustomize build --enable-helm`. Ngắn gọn. `kubectl kustomize` có thể không kèm Helm; Argo CD phải bật tùy chọn này.
- `helm template … > rendered.yaml`, commit, dùng làm resource. Rõ nhất khi review; phải nhớ render lại khi nâng cấp.
- `helm upgrade --post-renderer`: giữ release của Helm.

Cái giá: hook và rollback của Helm không còn hoạt động như thường (với hai cách đầu). Với app của *mình*: chọn một trong hai, đừng ghép ([CD-10](../../../01-software-engineering/concept-decisions/helm-vs-kustomize.md)).

## 4. Code minh họa

### 4.1 Sai
```yaml
# overlays/prod/kustomization.yaml
resources: [../staging]                 # đổi staging là đổi prod
patches: [{ path: deployment-full.yaml }]   # chép cả Deployment 90 dòng: base chỉ còn cái tên
```

### 4.2 Đúng
```yaml
# base/kustomization.yaml
apiVersion: kustomize.config.k8s.io/v1beta1
kind: Kustomization
resources: [deployment.yaml, service.yaml]
labels:
  - pairs: { app.kubernetes.io/part-of: shop }
configMapGenerator:
  - name: orders-config
    files: [application.yml]
```
```yaml
# overlays/prod/kustomization.yaml
apiVersion: kustomize.config.k8s.io/v1beta1
kind: Kustomization
namespace: shop-prod
resources: [../../base, hpa.yaml, pdb.yaml]
images:
  - name: ghcr.io/acme/orders
    newTag: 1.4.2
configMapGenerator:
  - name: orders-config
    behavior: merge
    files: [application-prod.yml]
patches:
  - target: { kind: Deployment, name: orders }
    patch: |
      apiVersion: apps/v1
      kind: Deployment
      metadata: { name: orders }
      spec:
        replicas: null
        template:
          spec:
            containers:
              - name: app
                resources:
                  requests: { cpu: "1", memory: 1Gi }
                  limits: { memory: 1Gi }
```
`replicas: null` xóa trường, để HPA làm chủ. `labels` mặc định *không* chạm vào selector; trường cũ `commonLabels` thì có, và selector là bất biến: thêm vào app đang chạy là apply lỗi.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Overlay chỉ có phần khác | review prod trong một phút | diff nhỏ, đúng trường |
| ConfigMap có hash | cấu hình mới có hiệu lực và lùi được | tham chiếu đổi → rollout |
| Mọi overlay trỏ base | đổi dev không chạm prod | không kế thừa chéo |

### 4.3 Legacy corner
Ba thư mục đã lệch: lấy prod làm base, tạo overlay prod *rỗng*, so `kustomize build overlays/prod` với bản đang chạy cho tới khi `kubectl diff` không ra gì. Rồi mới tới staging, dev; mỗi khác biệt phải trả lời "cố ý hay quên?". Đó là phần giá trị nhất của việc chuyển đổi.

## 5. Quan sát & đo đạc
```bash
kubectl kustomize overlays/prod | less
kubectl diff -k overlays/prod
diff <(kubectl kustomize overlays/staging) <(kubectl kustomize overlays/prod)   # hai môi trường khác nhau thật sự ở đâu
```
CI: build mọi overlay, `kubeconform` kiểm schema, đăng diff vào PR.

## 6. Trade-offs & khi nào KHÔNG dùng
Không có vòng lặp: 40 service cùng khuôn là 40 base, hoặc một chart Helm chung. Không có đóng gói phiên bản: tham chiếu base ở repo khác bằng URL git **phải** ghim `?ref=v1.2.0`. Không theo dõi tài nguyên đã xóa: bỏ file khỏi `resources` không xóa nó trong cluster; cần GitOps có prune.

## 7. Cạm bẫy production
1. **Patch sai tên container** → thêm container mới thiếu image, apply lỗi khó hiểu.
2. **`commonLabels` trên app đang chạy** → selector bất biến.
3. **ConfigMap cũ bị prune sớm** → rollback không có cấu hình.
4. **Base từ xa không ghim.**
5. **Phiên bản kustomize trong kubectl khác bản ở CI** → kết quả khác. Ghim một bản.
6. **`namePrefix` với tên trong chuỗi cấu hình** (URL trong `application.yml`) → không được sửa theo.

## 8. Liên hệ thực tế công việc
- `diff` cấu hình staging và production ở chỗ bạn. Bao nhiêu dòng khác là *cố ý*?

## 9. Self-check — Explain-back
1. Vì sao base phải apply được một mình?
2. Hai loại patch, khi nào dùng loại nào?
3. Hash trong tên ConfigMap mang lại hai lợi ích gì?
4. Vì sao không cho prod kế thừa staging?
5. Ghép Helm + Kustomize trong trường hợp nào?

## 10. Cheatsheet 1 trang
- `kubectl kustomize`, `kubectl diff -k`, `kubectl apply -k`.
- Strategic merge mặc định; JSON6902 cho xóa/vị trí.
- Generator → hash → rollout.
- Overlay → base, không overlay → overlay.
- `labels`, không `commonLabels`.

## 11. Tài liệu tham khảo
- [Kustomize reference](https://kubectl.docs.kubernetes.io/references/kustomize/) · Kubernetes, [Managing objects with Kustomize](https://kubernetes.io/docs/tasks/manage-kubernetes-objects/kustomization/) · [kubeconform](https://github.com/yannh/kubeconform).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CTR-17](../17-hpa-autoscaling/README.md)
