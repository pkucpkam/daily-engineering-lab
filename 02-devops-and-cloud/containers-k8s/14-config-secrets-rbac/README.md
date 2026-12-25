---
id: CTR-14
title: "ConfigMap, Secret, RBAC, ServiceAccount"
domain: 02-devops-and-cloud/containers-k8s
phase: Y2Q3
kind: lesson
status: draft
prerequisites: [CTR-13]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CTR-14 · ConfigMap, Secret, RBAC, ServiceAccount

> **TL;DR** — Cấu hình tách khỏi image; bí mật tách khỏi cấu hình; quyền tách theo từng danh tính.
> - Secret của Kubernetes là **base64, không phải mã hóa**. Ai đọc được object là đọc được mật khẩu.
> - An toàn hay không phụ thuộc bốn thứ: RBAC, mã hóa etcd, ai tạo được pod, và nó có nằm trong git không.
> - RBAC chỉ có *cho phép*, không có *cấm*. Quyền là hợp của mọi binding.
> - Ai **tạo được pod** trong namespace thì đọc được *mọi Secret* của namespace đó.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-13](../13-storage-pv-pvc/README.md) |

**Phạm vi bắt buộc**
- inject config
- Secret không phải mã hóa
- external secrets
- RBAC Role/ClusterRole
- ServiceAccount token
- Pod Security Standards

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Secret K8s có an toàn không? → §3.3
- Cấp quyền tối thiểu cho CI deploy vào 1 namespace? → §3.6

**Ý tưởng lab / demo**
- RBAC cho service account chỉ deploy được namespace dev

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
| 1 (60') | §1–§3.4 | E1, E2, E3 | kể được bốn đường đọc trộm một Secret |
| 2 (45') | §3.5–§6 | E4, E5 | viết Role cho CI từ danh sách việc nó làm, không chép mẫu |
| 3 (60') | §7–§10 | [lab/](./lab/README.md), E6–E8 | `kubectl auth can-i` trả đúng bảng bạn dự đoán |

**Hướng tiếp cận:** với mỗi danh tính (người, CI, pod), hỏi: *nếu nó bị chiếm, kẻ đó đi được tới đâu?*

## 1. Vấn đề: tại sao phải biết cái này?

Tài khoản CI có `cluster-admin` "cho nhanh". Một pipeline bị chèn mã. Kẻ tấn công đọc Secret của mọi namespace, gồm cả khóa của hệ thanh toán, dù pipeline đó chỉ deploy trang giới thiệu.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** khách sạn. *ServiceAccount* là thẻ khóa. *Role* là danh sách cửa được mở. *RoleBinding* là việc nạp danh sách đó vào thẻ. *Secret* là ngăn kéo trong phòng: không khóa riêng, ai vào được phòng là mở được.

```mermaid
flowchart LR
    SA["ServiceAccount ci-deployer"] --> RB["RoleBinding (ns dev)"]
    R["Role deployer (ns dev)<br/>deployments: get, patch…"] --> RB
    RB --> OK["ns dev: được deploy"]
    SA -.->|"không có binding"| X["ns prod: 403"]
    CM["ConfigMap"] --> P["pod"]
    S["Secret"] --> P
    SA2["ServiceAccount của pod"] --> P
```
**Chỗ ẩn dụ không còn đúng:** thẻ khách sạn hỏng thì lễ tân biết. Quyền thừa trong RBAC im lặng cho tới ngày bị dùng.

## 3. Cơ chế bên trong

### 3.1 Đưa cấu hình vào pod
| Cách | Cập nhật khi ConfigMap đổi | Ghi chú |
| :--- | :--- | :--- |
| Biến môi trường | **không**, tới khi pod khởi động lại | đơn giản; lộ qua `/proc`, crash dump, log |
| Mount thành file | có, sau ~1 phút | app phải tự đọc lại; mount kiểu `subPath` thì *không* cập nhật |

Vì vậy đổi ConfigMap mà không rollout sẽ để các pod chạy cấu hình khác nhau tùy thời điểm khởi động. Cách sạch: tên có hash (`app-config-7f2c`) nên đổi nội dung = đổi template = rollout có kiểm soát. Kustomize làm sẵn ([CTR-16](../16-kustomize/README.md)). `immutable: true` chặn sửa nhầm.

### 3.2 Secret khác ConfigMap ở đâu?
Rất ít: được mã base64, có kiểu, kubelet giữ trong tmpfs thay vì đĩa, không hiện khi `describe`, và *có thể* phân quyền riêng. Base64 là cách viết, không phải bảo vệ.

### 3.3 Secret K8s có an toàn không?
**Mặc định: không đủ.** Các đường lộ:

1. **RBAC:** ai có `get`/`list`/`watch` trên `secrets`. `list` cũng trả về nội dung, không chỉ tên.
2. **Tạo pod:** không có quyền đọc Secret nhưng tạo được pod thì gắn Secret vào pod rồi in ra. Tương tự `pods/exec`.
3. **etcd:** không bật mã hóa thì nằm dạng rõ, kể cả trong *bản backup* etcd. EKS/GKE cho bật mã hóa bằng KMS.
4. **Git:** YAML của Secret đẩy lên repo.
5. **App:** in biến môi trường, trang `/actuator/env`, công cụ APM.
6. **Node:** ai có root trên node đọc được Secret của mọi pod ở đó.

Đủ dùng khi: bật mã hóa etcd + RBAC chặt + không vào git + namespace là ranh giới thật. Vẫn thiếu: xoay vòng, kiểm toán, thời hạn. Đó là phần của kho bí mật ngoài.

### 3.4 Kho bí mật ngoài
**External Secrets Operator (ESO):** đọc từ AWS Secrets Manager/Vault, tạo Secret K8s. Git chỉ chứa *tham chiếu*. Secret vẫn tồn tại trong cluster.
**CSI Secrets Store:** gắn thẳng vào pod dạng file, không tạo Secret K8s.
**Sealed Secrets / SOPS:** mã hóa rồi đưa vào git; đơn giản, không cần kho; xoay vòng thủ công.

So sánh sâu: [IAC-08](../../iac-terraform/08-secrets-vault/README.md); trong GitOps: [CICD-11](../../ci-cd-pipelines/11-gitops-argocd/README.md).

### 3.5 RBAC
Câu quyền: *ai* được làm *động từ* gì trên *tài nguyên* nào trong *phạm vi* nào.

| | Phạm vi |
| :--- | :--- |
| `Role` + `RoleBinding` | một namespace |
| `ClusterRole` + `ClusterRoleBinding` | toàn cluster |
| `ClusterRole` + `RoleBinding` | định nghĩa chung, áp trong *một* namespace. Rất tiện |

Điểm cần nhớ:
- Chỉ cộng dồn. Không có "trừ secrets ra".
- `resourceNames` giới hạn theo tên, nhưng không áp dụng được cho `create` (chưa có tên), và `list` thì phải lọc đúng tên.
- Tài nguyên con là quyền riêng: `pods/exec`, `pods/log`, `deployments/scale`.
- Các quyền tương đương quyền cao nhất: `*`; `create pods`; `escalate`, `bind`, `impersonate`; sửa RoleBinding.
- Bạn không cấp được quyền mà mình không có (trừ khi có `escalate`).

### 3.6 Cấp quyền tối thiểu cho CI deploy vào 1 namespace?
Đi từ *việc*, không từ mẫu:

| Việc | Quyền |
| :--- | :--- |
| `kubectl apply` Deployment, Service, ConfigMap | `get, create, patch` trên đúng các loại đó |
| `rollout status` | `get, list, watch` deployments, replicasets |
| xem lỗi khi hỏng | `get, list` pods, events; `get` pods/log |
| **không** | `secrets`, `pods/exec`, `delete`, `roles`, mọi thứ cấp cluster |

Lưu ý trung thực: CI tạo được Deployment, nghĩa là *tạo được pod*, nghĩa là *vẫn đọc được Secret của namespace đó* bằng đường vòng. Vì vậy ranh giới thật là **namespace**: mỗi môi trường, mỗi hệ nhạy cảm một namespace (hoặc cluster) riêng.

Token: dùng loại ngắn hạn. `kubectl create token ci-deployer --duration=15m`, hoặc OIDC từ GitHub thẳng vào cluster/EKS. Tránh Secret kiểu `service-account-token` sống vĩnh viễn. Tốt nhất: GitOps, CI không cần quyền vào cluster.

### 3.7 ServiceAccount của pod
Mỗi pod chạy dưới một ServiceAccount; token được gắn vào `/var/run/secrets/...`, tự xoay, có hạn. App của bạn thường *không* gọi API Kubernetes: tắt đi bằng `automountServiceAccountToken: false`. Với AWS, chính token này đổi lấy IAM role (IRSA, hoặc EKS Pod Identity), thay cho access key trong pod.

### 3.8 Pod Security Standards
Ba mức, đặt bằng nhãn namespace: `privileged`, `baseline`, `restricted`. `restricted` đòi: không chạy root, không leo quyền, bỏ hết capability, seccomp mặc định. Bật `warn` trước, sửa, rồi `enforce`.

## 4. Code minh họa

### 4.1 Sai
```yaml
kind: ClusterRoleBinding                     # CI là vua cả cluster
subjects: [{ kind: ServiceAccount, name: ci, namespace: dev }]
roleRef: { kind: ClusterRole, name: cluster-admin, apiGroup: rbac.authorization.k8s.io }
```

### 4.2 Đúng: CI chỉ vào dev
```yaml
apiVersion: v1
kind: ServiceAccount
metadata: { name: ci-deployer, namespace: dev }
---
apiVersion: rbac.authorization.k8s.io/v1
kind: Role
metadata: { name: deployer, namespace: dev }
rules:
  - apiGroups: [apps]
    resources: [deployments]
    verbs: [get, list, watch, create, patch]
  - apiGroups: [apps]
    resources: [replicasets]
    verbs: [get, list, watch]
  - apiGroups: [""]
    resources: [services, configmaps]
    verbs: [get, list, create, patch]
  - apiGroups: [""]
    resources: [pods, pods/log, events]
    verbs: [get, list]
---
apiVersion: rbac.authorization.k8s.io/v1
kind: RoleBinding
metadata: { name: ci-deployer, namespace: dev }
subjects: [{ kind: ServiceAccount, name: ci-deployer, namespace: dev }]
roleRef: { kind: Role, name: deployer, apiGroup: rbac.authorization.k8s.io }
```

### 4.3 Pod chặt chẽ và cấu hình
```yaml
spec:
  serviceAccountName: orders
  automountServiceAccountToken: false
  securityContext: { runAsNonRoot: true, runAsUser: 10001, seccompProfile: { type: RuntimeDefault } }
  containers:
    - name: app
      image: ghcr.io/acme/orders:1.4.2
      securityContext: { allowPrivilegeEscalation: false, readOnlyRootFilesystem: true, capabilities: { drop: [ALL] } }
      envFrom: [{ configMapRef: { name: orders-config } }]
      env: [{ name: SPRING_CONFIG_IMPORT, value: "optional:configtree:/etc/secrets/" }]
      volumeMounts:
        - { name: secrets, mountPath: /etc/secrets, readOnly: true }
        - { name: tmp, mountPath: /tmp }
  volumes:
    - { name: secrets, secret: { secretName: orders-db, defaultMode: 0440 } }
    - { name: tmp, emptyDir: {} }
```
`configtree` của Spring Boot biến mỗi file thành một property: file `spring.datasource.password` trong thư mục đó thành đúng property ấy. Mật khẩu không nằm trong biến môi trường.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Role theo việc, trong một namespace | CI bị chiếm chỉ mất dev | không có binding ở prod là 403 |
| Bí mật là file | không lộ ở `/actuator/env`, crash dump | tmpfs, quyền 0440 |
| `readOnlyRootFilesystem` | mã độc không ghi được công cụ | chỉ `/tmp` ghi được; Tomcat cần nó |

### 4.4 Legacy corner
App đọc `C:\config\app.properties`: mount Secret/ConfigMap thành *file cùng đường dẫn*, không sửa code. Mật khẩu trộn trong file cấu hình lớn: tách dần bằng cách để init container ghép mẫu + bí mật vào `emptyDir` (`medium: Memory`).

## 5. Quan sát & đo đạc
```bash
kubectl auth can-i --list --as=system:serviceaccount:dev:ci-deployer -n dev
kubectl auth can-i get secrets --as=system:serviceaccount:dev:ci-deployer -n prod     # no
kubectl get clusterrolebinding -o json | jq -r '.items[]|select(.roleRef.name=="cluster-admin")|.subjects[]?|"\(.kind) \(.name)"'
```
Bật audit log API server: ai `get`/`list` secrets. Cảnh báo khi người (không phải controller) đọc Secret ở prod.

## 6. Trade-offs & khi nào KHÔNG dùng
RBAC quá nhỏ giọt: mỗi lần thêm loại tài nguyên là một ticket. Cân bằng: ClusterRole chung `app-deployer`, gắn bằng RoleBinding cho từng namespace.

Kho bí mật ngoài: đáng khi có nhiều hệ, cần xoay vòng và kiểm toán. Đội nhỏ: SOPS + mã hóa etcd là khởi đầu tử tế.

## 7. Cạm bẫy production
1. **`list secrets` tưởng vô hại.**
2. **`echo` thay `echo -n` khi mã base64** → mật khẩu có xuống dòng ở cuối. Dùng `--from-literal` hoặc `stringData`.
3. **Dùng ServiceAccount `default`** và gắn quyền cho nó → mọi pod trong namespace thừa hưởng.
4. **Đổi Secret mà không rollout.**
5. **Mount `subPath`** không cập nhật.
6. **Xóa Secret/ConfigMap cũ** trong khi ReplicaSet cũ cần nó để rollback.

## 8. Liên hệ thực tế công việc
- Ai ở chỗ bạn đọc được mật khẩu DB production ngay bây giờ? Đếm cả hệ CI và người có quyền vào node.

## 9. Self-check — Explain-back
1. Bốn đường lộ Secret không cần quyền `get secrets`?
2. Khi nào ConfigMap đổi mà pod không thấy?
3. `ClusterRole` + `RoleBinding` cho kết quả gì?
4. Vì sao CI không có quyền secrets vẫn chưa tuyệt đối an toàn?
5. IRSA/Pod Identity thay cho cái gì?

## 10. Cheatsheet 1 trang
- Secret = base64. Mã hóa etcd + RBAC + không vào git.
- Role theo việc; namespace là ranh giới; token ngắn hạn.
- `automountServiceAccountToken: false`, `runAsNonRoot`, `drop: [ALL]`.
- Đổi cấu hình = tên mới có hash = rollout.
- `kubectl auth can-i --list --as=…`.

## 11. Tài liệu tham khảo
- Kubernetes: [Secrets good practices](https://kubernetes.io/docs/concepts/security/secrets-good-practices/) · [RBAC good practices](https://kubernetes.io/docs/concepts/security/rbac-good-practices/) · [Pod Security Standards](https://kubernetes.io/docs/concepts/security/pod-security-standards/) · [Encrypting data at rest](https://kubernetes.io/docs/tasks/administer-cluster/encrypt-data/).
- [External Secrets Operator](https://external-secrets.io/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CTR-15](../15-helm/README.md)
