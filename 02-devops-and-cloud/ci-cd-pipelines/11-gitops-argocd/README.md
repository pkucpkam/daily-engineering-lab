---
id: CICD-11
title: "GitOps với Argo CD"
domain: 02-devops-and-cloud/ci-cd-pipelines
phase: Y2Q3
kind: lesson
status: draft
prerequisites: [CICD-10]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CICD-11 · GitOps với Argo CD

> **TL;DR** — GitOps: git là *nguồn sự thật duy nhất* về cluster nên trông ra sao, và một agent **trong** cluster liên tục kéo thực tế về phía git.
> - CI build image rồi *sửa một dòng trong git*. CI không cần quyền vào cluster.
> - `kubectl edit` trên production: bị báo `OutOfSync`, và nếu bật self-heal thì bị ghi đè trong giây lát.
> - Rollback = `git revert`.
> - Bí mật: trong git chỉ có *bản mã hóa* hoặc *tham chiếu*.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | CI/CD & Delivery |
| **Tiên quyết** | [CICD-10](../10-db-migration-expand-contract/README.md) |

**Phạm vi bắt buộc**
- nguyên lý GitOps
- Application, sync policy, self-heal, prune
- ApplicationSet
- app-of-apps
- promote giữa môi trường

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Ai đó kubectl edit trực tiếp thì Argo CD làm gì? → §3.3
- Lưu secret trong GitOps thế nào? → §3.5

**Ý tưởng lab / demo**
- Argo CD quản lý Project 1 trên kind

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
| 1 (60') | §1–§3.4 | E1, E2, E3 | phân biệt được sync, self-heal, prune bằng ví dụ |
| 2 (45') | §3.5–§6 | E4, E5 | vẽ đường promote một image từ dev tới prod qua các commit |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | tự phá cluster bằng tay và xem nó tự sửa |

**Hướng tiếp cận:** bắt đầu *không* bật tự động gì. Nhìn Argo CD chỉ ra khác biệt vài ngày. Rồi bật auto-sync, sau cùng mới self-heal và prune.

## 1. Vấn đề: tại sao phải biết cái này?

"Production đang chạy cấu hình gì?" Câu trả lời thật: YAML trong git, cộng ba lần `kubectl edit`, cộng một `helm upgrade --set` từ máy của người đã nghỉ việc. Cluster hỏng thì không dựng lại được. Còn CI giữ kubeconfig quản trị của production.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** nhiệt kế thông minh. Bạn đặt 24 độ (git). Nó tự đo và chỉnh mãi. Ai mở cửa sổ (`kubectl edit`) thì nó kéo về 24. Muốn 26 độ thì *đổi số đặt*, đừng mở cửa sổ.

```mermaid
flowchart LR
    D["dev merge code"] --> CI["CI: test, build, push image"]
    CI -->|"PR: đổi tag/digest"| G[("repo cấu hình")]
    G -->|"kéo, vài phút hoặc webhook"| A["Argo CD<br/>trong cluster"]
    A -->|"so và áp"| K["Kubernetes"]
    K -->|"trạng thái thật"| A
    X["kubectl edit"] -.->|"lệch"| K
    A -.->|"self-heal: ghi đè"| K
```
**Chỗ ẩn dụ không còn đúng:** nhiệt kế đo đúng một thứ. Git chỉ mô tả *manifest*: dữ liệu trong DB, bản ghi DNS bên ngoài, và thứ do controller khác tạo không nằm trong đó.

## 3. Cơ chế bên trong

### 3.1 Bốn nguyên lý
Khai báo; có phiên bản và bất biến; *kéo* tự động; điều hòa liên tục. Chỉ "để YAML trong git rồi CI chạy `kubectl apply`" thiếu hai nguyên lý sau: lệch xảy ra giữa hai lần deploy không ai biết.

### 3.2 Application
Đơn vị của Argo CD: *nguồn* (repo, đường dẫn, revision) + *đích* (cluster, namespace) + *chính sách*. Hai trạng thái độc lập:
- **Sync:** `Synced`/`OutOfSync`, có khớp git không.
- **Health:** `Healthy`/`Progressing`/`Degraded`, có chạy tốt không.

`Synced` + `Degraded` là chuyện thường: bạn đã triển khai chính xác một thứ hỏng.

### 3.3 Ai đó kubectl edit trực tiếp thì Argo CD làm gì?
| Cấu hình | Chuyện xảy ra |
| :--- | :--- |
| không auto-sync | báo `OutOfSync`, hiện diff, chờ người |
| auto-sync, không self-heal | báo `OutOfSync` nhưng **không** sửa: auto-sync chỉ chạy khi *git* đổi |
| auto-sync + `selfHeal: true` | ghi đè theo git, thường trong vài giây |

Chỉ *trường có trong git* mới được so. Ai thêm một trường mà git không nhắc tới (ví dụ `replicas` do HPA ghi): không lệch. Tài nguyên *mới* tạo bằng tay cũng không bị đụng tới: nó không thuộc Application.

Khẩn cấp cần sửa tay: tắt auto-sync của *đúng app đó*, sửa, rồi đưa thay đổi vào git ngay, bật lại. Không tắt mà sửa thì bạn sẽ đánh nhau với self-heal giữa sự cố.

### 3.4 Prune, sync wave, hook
- `prune: true`: xóa khỏi git thì xóa trong cluster. Mặc định *tắt*. Bảo vệ thứ quý: annotation `argocd.argoproj.io/sync-options: Prune=false` cho PVC, namespace.
- **Sync wave:** `argocd.argoproj.io/sync-wave: "-1"` áp trước. Dùng cho CRD, namespace.
- **Hook** `PreSync`: Job migration chạy trước Deployment; hỏng thì dừng. Migration vẫn phải tương thích ngược ([CICD-10](../10-db-migration-expand-contract/README.md)).

### 3.5 Lưu secret trong GitOps thế nào?
Không bao giờ để Secret thường (base64) trong git. Ba cách:

| Cách | Trong git | Cần gì | Hợp |
| :--- | :--- | :--- | :--- |
| **External Secrets Operator** | tham chiếu: "lấy `prod/orders/db`" | kho ngoài (AWS SM, Vault) | mặc định khi đã có kho |
| **Sealed Secrets** | bản mã, chỉ controller của cluster giải được | sao lưu khóa của controller | cluster nhỏ, không có kho |
| **SOPS** (age/KMS) | file mã hóa từng giá trị, diff đọc được | plugin cho Argo CD | đội đã dùng SOPS |

ESO tốt nhất cho xoay vòng: đổi ở kho, không cần commit. Nhưng nhớ: đổi Secret không tự khởi động lại pod.

Sealed Secrets: mất khóa riêng của controller = mất mọi bí mật; bản mã gắn với namespace + tên.

Nếu lỡ commit bí mật: *xoay ngay*, viết lại lịch sử git không đủ ([SEC-05](../../../01-software-engineering/security/05-secret-handling/README.md)).

### 3.6 Promote giữa các môi trường
Cấu trúc nên dùng: **thư mục cho mỗi môi trường trên một nhánh**, không phải mỗi môi trường một nhánh (nhánh lệch nhau và merge mang theo thứ không muốn).
```text
config-repo/
├── apps/orders/{base, overlays/dev, overlays/staging, overlays/prod}
└── argocd/{dev, staging, prod}/orders.yaml
```
1. CI build `orders@sha256:4f2a…`, tự commit vào `overlays/dev`.
2. Staging: PR đổi *cùng digest*, tự gộp khi dev khỏe.
3. Prod: PR có người duyệt. Diff đúng một dòng.

Cùng digest đi qua ba nơi: thứ bạn thử là thứ bạn chạy. Repo cấu hình *tách* khỏi repo mã: nếu chung, commit của CI kích lại CI.

### 3.7 App-of-apps và ApplicationSet
**App-of-apps:** một Application trỏ tới thư mục chứa các Application khác. Dựng cả cluster bằng một lệnh. Nguy hiểm: xóa app gốc có thể xóa dây chuyền tất cả.
**ApplicationSet:** sinh Application từ generator (danh sách cluster, thư mục trong git, PR). Ví dụ: mỗi PR một môi trường xem thử, tự xóa khi đóng PR.

## 4. Code minh họa

### 4.1 Sai
```yaml
- run: kubectl --kubeconfig <(echo "$PROD_KUBECONFIG") apply -f k8s/     # CI cầm chìa khóa production; không ai biết khi lệch
```

### 4.2 Đúng: Application
```yaml
apiVersion: argoproj.io/v1alpha1
kind: Application
metadata:
  name: orders-prod
  namespace: argocd
spec:
  project: shop                                 # giới hạn repo, namespace, loại tài nguyên được phép
  source:
    repoURL: https://github.com/acme/config.git
    path: apps/orders/overlays/prod
    targetRevision: main
  destination: { server: https://kubernetes.default.svc, namespace: shop-prod }
  syncPolicy:
    automated: { prune: true, selfHeal: true }
    syncOptions: [CreateNamespace=true, ServerSideApply=true]
    retry: { limit: 3, backoff: { duration: 10s, factor: 2, maxDuration: 2m } }
```

### 4.3 CI chỉ sửa git
```yaml
  promote-dev:
    needs: image
    runs-on: ubuntu-24.04
    permissions: { contents: read }
    steps:
      - uses: actions/checkout@v4
        with: { repository: acme/config, token: "${{ secrets.CONFIG_REPO_TOKEN }}" }   # token chỉ ghi được repo này
      - run: |
          cd apps/orders/overlays/dev
          kustomize edit set image ghcr.io/acme/orders=ghcr.io/acme/orders@${{ needs.image.outputs.digest }}
          git config user.name ci-bot && git config user.email ci-bot@users.noreply.github.com
          git commit -am "orders dev: ${{ github.sha }}" && git push
```

### 4.4 Bí mật bằng ESO
```yaml
apiVersion: external-secrets.io/v1
kind: ExternalSecret
metadata: { name: orders-db }
spec:
  refreshInterval: 1h
  secretStoreRef: { kind: ClusterSecretStore, name: aws }
  target: { name: orders-db }
  data:
    - secretKey: password
      remoteRef: { key: prod/orders/db, property: password }
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Agent kéo từ trong cluster | CI bị chiếm không vào được production | không mở API server ra ngoài, không kubeconfig trong CI |
| Self-heal ở prod | trạng thái thật luôn giải thích được bằng git | lệch bị xóa |
| Promote bằng PR | có ai, khi nào, vì sao, cho kiểm toán | lịch sử git là nhật ký deploy |

### 4.5 Legacy corner
Chưa có Kubernetes vẫn dùng được nửa đầu: Ansible + git + chạy định kỳ ở chế độ `--check` để *báo lệch* ([IAC-06](../../iac-terraform/06-ansible-fundamentals/README.md)). Cluster đã có hàng trăm tài nguyên tạo tay: xuất YAML, dọn, tạo Application *không tự động*, sửa cho tới khi diff rỗng, rồi mới bật auto-sync. Prune bật sau cùng.

## 5. Quan sát & đo đạc
```bash
argocd app diff orders-prod
argocd app history orders-prod
kubectl -n argocd get app
```
Cảnh báo: `argocd_app_info{sync_status="OutOfSync"}` quá 15 phút; `health_status="Degraded"`. Đo: thời gian từ commit tới pod Ready; số lần sửa tay mỗi tháng.

## 6. Trade-offs & khi nào KHÔNG dùng
Được: kiểm toán, dựng lại cluster, quyền gọn. Mất: vòng phản hồi gián tiếp (CI xanh chỉ nghĩa là *git đã đổi*, phải chờ Argo CD báo khỏe), một hệ nữa để vận hành, repo cấu hình bận rộn.

Một cluster, một đội 3 người: `kubectl apply -k` từ CI với quyền gọn ([CTR-14](../../containers-k8s/14-config-secrets-rbac/README.md)) là đủ. **Flux** cùng nguyên lý, không giao diện, nhẹ hơn.

## 7. Cạm bẫy production
1. **HPA và `replicas`** trong git → giằng nhau. Bỏ `replicas`, hoặc `ignoreDifferences`.
2. **Prune + đổi tên thư mục** → Argo CD thấy "mọi thứ biến mất" và xóa hết. Có chốt `allowEmpty: false` (mặc định) nhưng xóa *một phần* thì không chặn.
3. **`targetRevision: HEAD` của chart ngoài** → đổi mà không có commit của bạn.
4. **Argo CD có quyền cluster-admin** và ai cũng đăng nhập được → `AppProject` + SSO + RBAC.
5. **Webhook admission sửa object** → `OutOfSync` mãi mãi. Dùng server-side diff hoặc `ignoreDifferences`.
6. **Không ai theo dõi khi Argo CD dừng** → cluster vẫn chạy, nhưng mọi deploy đứng yên trong im lặng.

## 8. Liên hệ thực tế công việc
- Nếu cluster (hoặc server) chính của bạn biến mất tối nay, dựng lại từ git được bao nhiêu phần trăm? Phần còn lại nằm ở đâu?

## 9. Self-check — Explain-back
1. "YAML trong git + CI apply" thiếu gì so với GitOps?
2. Auto-sync khác self-heal ở điểm nào?
3. `Synced` + `Degraded` nghĩa là gì?
4. Ba cách để bí mật cùng GitOps, git chứa gì trong từng cách?
5. Vì sao thư mục cho mỗi môi trường tốt hơn nhánh?

## 10. Cheatsheet 1 trang
- Git = mong muốn; agent kéo; revert = rollback.
- auto-sync → selfHeal → prune, bật theo thứ tự đó.
- Repo cấu hình riêng; promote cùng digest qua PR.
- ESO / Sealed / SOPS; không Secret thô.
- Khẩn cấp: tắt auto-sync đúng app, sửa, đưa vào git, bật lại.

## 11. Tài liệu tham khảo
- [OpenGitOps principles](https://opengitops.dev/) · Argo CD: [Automated sync](https://argo-cd.readthedocs.io/en/stable/user-guide/auto_sync/) · [Best practices](https://argo-cd.readthedocs.io/en/stable/user-guide/best_practices/) · [Secret management](https://argo-cd.readthedocs.io/en/stable/operator-manual/secret-management/) · [ApplicationSet](https://argo-cd.readthedocs.io/en/stable/operator-manual/applicationset/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
