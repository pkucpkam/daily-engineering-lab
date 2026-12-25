# CTR-14 · Lab — CI chỉ deploy được vào dev

> **Mục tiêu:** ServiceAccount với quyền tối thiểu, chứng minh bằng thử vượt quyền.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**

## 1. Dựng
```bash
kubectl create ns dev; kubectl create ns prod
kubectl -n dev create secret generic db --from-literal=password=dev-pass
kubectl -n prod create secret generic db --from-literal=password=prod-pass
kubectl apply -f rbac.yaml        # README §4.2
```

## 2. Dự đoán rồi kiểm
```bash
can() { kubectl auth can-i "$@" --as=system:serviceaccount:dev:ci-deployer; }
```
| Lệnh | Đoán | Thật |
| :--- | :---: | :---: |
| `can create deployments -n dev` | | |
| `can patch deployments -n dev` | | |
| `can delete deployments -n dev` | | |
| `can create deployments -n prod` | | |
| `can get secrets -n dev` | | |
| `can create pods -n dev` | | |
| `can create pods/exec -n dev` | | |
| `can get pods/log -n dev` | | |
| `can list nodes` | | |
| `can create rolebindings -n dev` | | |

## 3. Dùng token thật, như CI
```bash
TOKEN=$(kubectl -n dev create token ci-deployer --duration=15m)
SERVER=$(kubectl config view --minify -o jsonpath='{.clusters[0].cluster.server}')
kubectl config view --raw --minify -o jsonpath='{.clusters[0].cluster.certificate-authority-data}' | base64 -d > ca.crt
ci() { kubectl --kubeconfig=/dev/null --server="$SERVER" --token="$TOKEN" --certificate-authority=ca.crt "$@"; }
ci -n dev create deployment web --image=nginx:1.27 --dry-run=client -o yaml > web.yaml
ci -n dev apply -f web.yaml && ci -n dev rollout status deploy/web
ci -n prod apply -f web.yaml                     # phải 403: đọc kỹ thông báo
```
Chú ý `--kubeconfig=/dev/null`: nếu quên, kubectl có thể dùng chứng chỉ admin sẵn có và bạn sẽ "chứng minh" sai.

## 4. Đường vòng
Làm E6 bằng hàm `ci`. Đọc được `dev-pass` không? Còn `prod-pass`?

## 5. Pod Security
```bash
kubectl label ns dev pod-security.kubernetes.io/enforce=restricted
kubectl -n dev rollout restart deploy/web; kubectl -n dev get events --field-selector type=Warning
```
nginx chạy root bị chặn. Đổi sang `nginxinc/nginx-unprivileged` và thêm `securityContext` như §4.3 cho tới khi qua.

## Kỳ vọng
`can create pods` là **no** (Role chỉ có deployments), nhưng bước 4 vẫn đọc được Secret của dev: controller tạo pod hộ.

## 🧹 Teardown
`kubectl delete ns dev prod; rm ca.crt web.yaml`

## Khi gặp lỗi
- `/dev/null` trên Git Bash bị kubectl.exe hiểu sai: tạo file rỗng `empty.yaml` và trỏ vào đó.
