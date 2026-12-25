---
id: CTR-15
title: "Helm charts"
domain: 02-devops-and-cloud/containers-k8s
phase: Y2Q3
kind: lesson
status: draft
prerequisites: [CTR-14]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CTR-15 · Helm charts

> **TL;DR** — Helm = **mẫu YAML + bảng giá trị + lịch sử cài đặt**. Chart là gói, values là interface, release là một lần cài có số thứ tự.
> - `helm template` render ra YAML: xem nó trước khi tin. `helm diff` trước khi upgrade.
> - `helm rollback` quay lại *manifest*, **không** quay lại dữ liệu hay migration.
> - Values càng ít càng tốt: mỗi giá trị là một lời hứa phải giữ.
> - Đưa hash ConfigMap vào annotation để đổi cấu hình là tự rollout.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-14](../14-config-secrets-rbac/README.md) |

**Phạm vi bắt buộc**
- chart structure
- values
- template functions
- hooks
- release & rollback
- chart repository
- library chart

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Helm rollback có rollback DB migration không? → §3.5
- Quản lý values nhiều môi trường? → §3.6

**Ý tưởng lab / demo**
- Viết chart chuẩn cho microservice của Project 1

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
| 1 (60') | §1–§3.4 | E1, E2, E3 | đọc một template và đoán đúng YAML ra |
| 2 (45') | §3.5–§6 | E4, E5 | nói được rollback trả lại gì, không trả lại gì |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | một chart cài được cho hai service và ba môi trường |

**Hướng tiếp cận:** viết YAML thuần chạy được trước. Rồi thay *từng giá trị thật sự khác nhau* bằng biến. Bắt đầu từ `helm create` rồi xóa bớt thường cho ra chart có 80% thứ bạn không hiểu.

## 1. Vấn đề: tại sao phải biết cái này?

8 microservice, mỗi cái 5 file YAML, 3 môi trường: 120 file. Thêm `securityContext` cho tất cả là 24 chỗ sửa. Sót hai.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** mẫu hợp đồng của công ty. Chart là mẫu có chỗ trống; values là thông tin khách hàng; release là hợp đồng đã ký số 1, số 2, số 3. Quay về bản ký số 2 thì được, nhưng tiền đã chuyển theo bản số 3 thì không tự quay về.

```mermaid
flowchart LR
    C["chart/<br/>templates + values.yaml"] --> R{"render"}
    V["values-prod.yaml"] --> R
    S["--set image.tag=1.4.2"] --> R
    R --> Y["YAML"] --> A["API server"]
    R --> H["Secret sh.helm.release.v1.orders.v7<br/>lịch sử release"]
```
**Chỗ ẩn dụ không còn đúng:** hợp đồng là văn bản có nghĩa. Với Helm, template chỉ là *chuỗi ký tự*: nó không biết YAML là gì, nên thụt sai một dấu cách vẫn render ra và chỉ hỏng khi apply.

## 3. Cơ chế bên trong

### 3.1 Cấu trúc chart
```text
microservice/
├── Chart.yaml           # tên, version (của chart), appVersion (của app)
├── values.yaml          # giá trị mặc định = tài liệu của interface
├── values.schema.json   # kiểm kiểu, bắt lỗi gõ sai tên
└── templates/
    ├── _helpers.tpl     # hàm dùng chung, không sinh file
    ├── deployment.yaml
    ├── service.yaml
    └── NOTES.txt
```
`version` tăng khi *chart* đổi; `appVersion` chỉ là nhãn.

### 3.2 Thứ tự ghi đè
`values.yaml` của chart < `-f file1` < `-f file2` < `--set`. Map thì *trộn sâu*; **danh sách thì thay cả**: overlay ghi `env: [{A}]` là mất hết các phần tử mặc định. Vì vậy ưu tiên map trong values, và biến thành danh sách trong template.

### 3.3 Hàm hay dùng
`default`, `required "cần image.tag"`, `toYaml | nindent 8`, `include "x.labels" .`, `quote`. Dấu `{{-` xóa khoảng trắng phía trước. `quote` quan trọng: `"yes"`, `"1.10"`, `"0123"` không có nháy bị YAML đổi kiểu.

### 3.4 Release và rollback
Mỗi `install/upgrade` ghi một Secret chứa manifest đã render. `upgrade` so **ba bên**: manifest cũ, manifest mới, trạng thái thật trong cluster. `helm upgrade --install --atomic --timeout 5m`: hỏng thì tự quay lại (Helm 4 đổi tên cờ thành `--rollback-on-failure`; xem `helm upgrade --help` của bản bạn dùng).

### 3.5 Helm rollback có rollback DB migration không?
**Không.** `helm rollback orders 6` áp lại manifest của bản 6: Deployment, ConfigMap, Service. Dữ liệu trong DB, message đã gửi, PVC: không đụng tới.

Hook làm vấn đề rõ hơn. Migration thường chạy bằng Job có `helm.sh/hook: pre-upgrade`. Khi rollback, hook `pre-upgrade` *không* chạy; chỉ `pre-rollback`/`post-rollback` chạy nếu có. Đừng viết `pre-rollback` để "undo schema": undo của thêm cột là xóa cột cùng dữ liệu.

Cách đúng: migration luôn tương thích ngược ([CICD-10](../../ci-cd-pipelines/10-db-migration-expand-contract/README.md)), nên bản 6 chạy được trên schema của bản 7 và rollback chỉ cần đổi mã.

Hai bẫy nữa: hook thất bại làm release ở trạng thái `failed`; tài nguyên của hook *không thuộc* release nên phải tự dọn (`hook-delete-policy: before-hook-creation,hook-succeeded`).

### 3.6 Quản lý values nhiều môi trường?
```text
deploy/orders/
├── values.yaml            # chung: 90%
├── values-dev.yaml        # chỉ phần KHÁC
├── values-staging.yaml
└── values-prod.yaml
```
Quy tắc:
1. File môi trường chỉ chứa phần khác nhau. Trên 15 dòng: xem lại, có thể môi trường đang lệch thật.
2. **Cùng phiên bản chart** từ dev tới prod; ghim trong git.
3. Phiên bản image do pipeline ghi, theo digest hoặc tag bất biến.
4. Không bí mật trong values: chỉ *tên* Secret.
5. Template không có `{{ if eq .Values.env "prod" }}`: đó là cấu hình trốn trong mã. Mở thành giá trị (`replicas`, `hpa.enabled`).
6. CI render cả ba môi trường cho mỗi PR và đăng diff.

### 3.7 Library chart và chart chung
**Chart chung** (`microservice`): 40 service dùng *cùng một* chart, mỗi cái một file values. Sửa một chỗ. **Library chart** (`type: library`): chỉ chứa hàm, mỗi service vẫn có chart riêng. Bắt đầu với chart chung; service nào khác hẳn thì cho nó chart riêng thay vì thêm `if`.

### 3.8 Phân phối
OCI registry: `helm push microservice-1.3.0.tgz oci://ghcr.io/acme/charts`. Cùng nơi, cùng quyền với image. Chart của người khác: ghim `--version`, đọc YAML render ra trước lần đầu cài.

## 4. Code minh họa

### 4.1 Sai
```gotemplate
image: {{ .Values.image }}                     # quên tag → lỗi lúc 2 giờ sáng, không phải lúc render
env:
{{ toYaml .Values.env }}                       # thiếu nindent: YAML vỡ
```

### 4.2 Đúng: `templates/deployment.yaml`
```gotemplate
apiVersion: apps/v1
kind: Deployment
metadata:
  name: {{ include "ms.name" . }}
  labels: {{- include "ms.labels" . | nindent 4 }}
spec:
  {{- if not .Values.autoscaling.enabled }}
  replicas: {{ .Values.replicas }}
  {{- end }}
  selector:
    matchLabels: {{- include "ms.selectorLabels" . | nindent 6 }}
  template:
    metadata:
      labels: {{- include "ms.labels" . | nindent 8 }}
      annotations:
        checksum/config: {{ include (print $.Template.BasePath "/configmap.yaml") . | sha256sum }}
    spec:
      containers:
        - name: app
          image: "{{ .Values.image.repository }}:{{ required "image.tag là bắt buộc" .Values.image.tag }}"
          ports: [{ name: http, containerPort: {{ .Values.port }} }]
          envFrom:
            - configMapRef: { name: {{ include "ms.name" . }} }
            {{- with .Values.existingSecret }}
            - secretRef: { name: {{ . }} }
            {{- end }}
          resources: {{- toYaml .Values.resources | nindent 12 }}
```
`templates/_helpers.tpl`
```gotemplate
{{- define "ms.name" -}}
{{- .Release.Name | trunc 63 | trimSuffix "-" -}}
{{- end }}
{{- define "ms.selectorLabels" -}}
app.kubernetes.io/name: {{ include "ms.name" . }}
{{- end }}
{{- define "ms.labels" -}}
{{ include "ms.selectorLabels" . }}
app.kubernetes.io/version: {{ .Values.image.tag | quote }}
helm.sh/chart: {{ printf "%s-%s" .Chart.Name .Chart.Version }}
{{- end }}
```
`values.yaml`
```yaml
image: { repository: "", tag: "" }
replicas: 2
port: 8080
config: {}                 # map: SPRING_PROFILES_ACTIVE: prod
existingSecret: ""         # TÊN của Secret, không phải nội dung
autoscaling: { enabled: false, min: 2, max: 10 }
resources:
  requests: { cpu: 250m, memory: 512Mi }
  limits: { memory: 512Mi }
```
Nhãn trong `selectorLabels` **bất biến** sau lần cài đầu: đừng đưa phiên bản vào đó, nếu không lần upgrade sau sẽ bị từ chối.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `required` cho tag | lỗi hiện ở CI, không ở production | dừng lúc render |
| `checksum/config` | đổi cấu hình có hiệu lực ngay và rollback được | template đổi → rollout |
| Bỏ `replicas` khi có HPA | upgrade giữa giờ cao điểm không co về 2 | HPA là chủ của trường đó |

### 4.3 Legacy corner
Chart cũ viết cho Helm 2 (`requirements.yaml`, Tiller): không dùng tiếp; render ra YAML một lần rồi dựng lại. App đang chạy bằng YAML thuần muốn đưa vào Helm: thêm nhãn và annotation sở hữu (`meta.helm.sh/release-name`, `release-namespace`) để Helm *nhận nuôi* thay vì báo "already exists".

## 5. Quan sát & đo đạc
```bash
helm lint ./microservice -f values-prod.yaml
helm template orders ./microservice -f values-prod.yaml --set image.tag=1.4.2 | kubectl apply --dry-run=server -f -
helm diff upgrade orders ./microservice -f values-prod.yaml      # plugin helm-diff
helm history orders; helm get values orders; helm get manifest orders
```

## 6. Trade-offs & khi nào KHÔNG dùng
Xem [CD-10](../../../01-software-engineering/concept-decisions/helm-vs-kustomize.md). Tóm lại: một app, vài môi trường → [Kustomize](../16-kustomize/README.md) gọn hơn. Dưới GitOps, Argo CD chỉ dùng phần *render* của Helm: `helm list` không thấy gì, và rollback là `git revert`.

## 7. Cạm bẫy production
1. **`helm upgrade` không `-f` cũ**: giá trị trước đó không tự giữ lại như bạn nghĩ. Luôn truyền đủ file từ git; tránh `--reuse-values`.
2. **Release kẹt `pending-upgrade`** khi CI bị hủy giữa chừng → `helm rollback` về bản cuối tốt.
3. **CRD trong `crds/`** chỉ cài lần đầu, *không* được nâng cấp.
4. **`lookup`** trả rỗng khi `helm template` → render khác lúc cài.
5. **Sinh mật khẩu ngẫu nhiên trong template** → đổi sau mỗi lần upgrade.
6. **`kubectl edit`** trên tài nguyên của Helm.

## 8. Liên hệ thực tế công việc
- Mở `values.yaml` của một chart bạn đang dùng: giá trị nào chưa bao giờ khác mặc định?

## 9. Self-check — Explain-back
1. Chart, values, release là gì?
2. Thứ tự ghi đè, và vì sao danh sách nguy hiểm?
3. Rollback trả lại gì, không trả lại gì?
4. `checksum/config` giải quyết chuyện gì?
5. Vì sao không viết `if env == prod` trong template?

## 10. Cheatsheet 1 trang
- Render rồi mới tin: `template | dry-run=server`, `diff`.
- `required`, `quote`, `nindent`, `checksum/config`.
- Values: ít, là map, không bí mật.
- `upgrade --install --atomic`; ghim phiên bản chart.
- Rollback không đụng dữ liệu.

## 11. Tài liệu tham khảo
- Helm: [Chart best practices](https://helm.sh/docs/chart_best_practices/) · [Template guide](https://helm.sh/docs/chart_template_guide/) · [Hooks](https://helm.sh/docs/topics/charts_hooks/) · [OCI registries](https://helm.sh/docs/topics/registries/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CTR-16](../16-kustomize/README.md)
