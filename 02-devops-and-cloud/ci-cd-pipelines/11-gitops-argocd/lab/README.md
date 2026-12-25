# CICD-11 · Lab — Argo CD quản lý app trên kind

> **Mục tiêu:** app do git điều khiển; phá bằng tay và đo phản ứng.
> **Thời lượng:** 90 phút · **Cấp:** L3
> ⚠️ **Chưa chạy kiểm chứng.**

## 1. Cài
```bash
kind create cluster --name gitops
kubectl create ns argocd
kubectl apply -n argocd --server-side -f https://raw.githubusercontent.com/argoproj/argo-cd/stable/manifests/install.yaml
kubectl -n argocd rollout status deploy/argocd-server
kubectl -n argocd get secret argocd-initial-admin-secret -o jsonpath='{.data.password}' | base64 -d; echo
kubectl -n argocd port-forward svc/argocd-server 8443:443
```
Dùng nhánh `stable` chỉ cho lab; thật thì ghim phiên bản. `--server-side` vì CRD lớn vượt giới hạn annotation của apply thường.

## 2. Repo cấu hình
Repo public `lab-config` với cấu trúc [CTR-16](../../../containers-k8s/16-kustomize/lab/README.md): `apps/orders/base` và ba overlay. Image thử: `hashicorp/http-echo`. Không có gì nhạy cảm trong repo.

Tạo Application cho **dev**, *không* có `automated`. Xem trạng thái `OutOfSync` + `Missing`. Sync bằng tay.

## 3. Phá
Với mỗi dòng, **dự đoán** ở hai chế độ: (A) auto-sync; (B) thêm `selfHeal` và `prune`.

| Thao tác | A | B | Thời gian phản ứng (B) |
| :--- | :--- | :--- | ---: |
| `kubectl scale` | | | |
| `kubectl delete svc orders` | | | |
| `kubectl set image` | | | |
| `kubectl create cm tay` | | | |
| thêm nhãn bằng `kubectl label deploy` | | | |
| xóa `service.yaml` khỏi git | | | |

## 4. Đổi qua git
Đổi `newTag`, push. Bao lâu tới khi pod mới Ready? ______ Bấm *Refresh* thì sao? ______

## 5. Rollback
Đẩy tag không tồn tại. Trạng thái Sync và Health là gì? Khách có bị ảnh hưởng không? `git revert`, đo thời gian.

## 6. Bí mật
Cài Sealed Secrets, tạo một `SealedSecret`, commit, sync. Thử đổi `namespace` của nó: giải mã được không? Xóa cluster, dựng lại: vì sao không giải mã được nữa?

## 7. Dựng lại từ số không
Viết app-of-apps cho cả ba môi trường. `kind delete cluster`, tạo lại, cài Argo CD, áp *một* file. Thời gian tới khi mọi thứ xanh: ______

## Kỳ vọng
Nhãn thêm bằng tay không bị xóa (git không nhắc tới). ConfigMap tạo tay không bị đụng.

## 🧹 Teardown
`kind delete cluster --name gitops`

## Khi gặp lỗi
- `ComparisonError … failed to load target state`: sai đường dẫn hoặc repo private chưa khai quyền.
- Kẹt `Progressing`: Ingress không có địa chỉ (kind không có LB) được coi là chưa khỏe.
