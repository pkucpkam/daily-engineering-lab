# CTR-18 · Lab — Sáu manifest hỏng

> **Mục tiêu:** luyện phản xạ chẩn đoán. **Thời lượng:** 90–120 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần cluster kind.

Lưu từng khối thành file, apply *từng cái một* trong namespace `broken`. Không đọc kỹ YAML trước: hãy để cluster nói cho bạn biết.

Luật: ghi câu "kẹt ở ___ vì ___, bằng chứng là ___" **trước khi** sửa.

```bash
kubectl create ns broken && kubectl config set-context --current --namespace=broken
kubectl create secret generic db --from-literal=password=lab
```

**1.yaml**
```yaml
apiVersion: apps/v1
kind: Deployment
metadata: { name: one }
spec:
  selector: { matchLabels: { app: one } }
  template:
    metadata: { labels: { app: uno } }
    spec: { containers: [{ name: c, image: nginx:1.27 }] }
```
**2.yaml**
```yaml
apiVersion: v1
kind: Pod
metadata: { name: two }
spec:
  containers:
    - name: c
      image: nginx:1.27
      resources: { requests: { cpu: "64" } }
```
**3.yaml**
```yaml
apiVersion: v1
kind: Pod
metadata: { name: three }
spec:
  containers:
    - name: c
      image: nginx:1.27
      env: [{ name: PW, valueFrom: { secretKeyRef: { name: db, key: passwd } } }]
```
**4.yaml**
```yaml
apiVersion: v1
kind: Pod
metadata: { name: four }
spec:
  containers: [{ name: c, image: "busybox:1.36", command: ["sh", "-c", "echo started; sleep 1 &"] }]
```
**5.yaml**
```yaml
apiVersion: v1
kind: Pod
metadata: { name: five, labels: { app: five } }
spec:
  containers:
    - name: c
      image: nginx:1.27
      readinessProbe: { httpGet: { path: /, port: 8080 }, periodSeconds: 3 }
```
**6.yaml**
```yaml
apiVersion: v1
kind: Pod
metadata: { name: six, labels: { app: six } }
spec: { containers: [{ name: c, image: nginx:1.27 }] }
---
apiVersion: v1
kind: Service
metadata: { name: six }
spec: { selector: { app: siix }, ports: [{ port: 80 }] }
```
Kiểm 6 bằng `kubectl run t --rm -it --restart=Never --image=nicolaka/netshoot -- curl -m3 http://six`.

| # | STATUS thấy | Lệnh lộ nguyên nhân | Câu kết luận | Phút |
| :---: | :--- | :--- | :--- | ---: |
| 1 | | | | |
| 2 | | | | |
| 3 | | | | |
| 4 | | | | |
| 5 | | | | |
| 6 | | | | |

## Thêm: distroless
Pod chạy `gcr.io/distroless/java21-debian12` với một jar nhỏ; làm E6.

## Kỳ vọng
Số 4 là bẫy: log trông bình thường, exit code 0.

## 🧹 Teardown
`kubectl delete ns broken; kubectl config set-context --current --namespace=default`

## Khi gặp lỗi
- Image kéo chậm lần đầu: `ContainerCreating` một phút đầu là bình thường; `describe` cho biết đang `Pulling`.
