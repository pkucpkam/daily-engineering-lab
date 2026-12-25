# CTR-19 · Lab — Operator nhỏ cho `App`

> **Mục tiêu:** 5 dòng YAML → Deployment + Service tự phục hồi. **Thời lượng:** 120 phút · **Cấp:** L3
> ⚠️ **Chưa chạy kiểm chứng, mã Java chưa biên dịch.** Theo tài liệu JOSDK 5.x; ghim phiên bản, đối chiếu [Getting started](https://javaoperatorsdk.io/docs/getting-started/).

## 0. Bằng shell trước (20 phút)
Hiểu vòng lặp trước khi học framework:
```bash
while true; do
  kubectl get cm -l kind=app -o json | jq -r '.items[] | [.metadata.name, .data.image, .data.replicas] | @tsv' |
  while IFS=$'\t' read -r name image replicas; do
    kubectl create deployment "$name" --image="$image" --replicas="$replicas" --dry-run=client -o yaml |
      kubectl apply --server-side --force-conflicts -f - >/dev/null
  done
  sleep 5
done
```
```bash
kubectl create cm web --from-literal=image=nginx:1.27 --from-literal=replicas=2 && kubectl label cm web kind=app
```
Xóa Deployment, đợi 5 giây. Đó đã là một controller. Nó thiếu gì? Viết ra 4 thứ: ______

## 1. CRD
```yaml
apiVersion: apiextensions.k8s.io/v1
kind: CustomResourceDefinition
metadata: { name: apps.platform.acme.dev }
spec:
  group: platform.acme.dev
  scope: Namespaced
  names: { kind: App, plural: apps, singular: app }
  versions:
    - name: v1alpha1
      served: true
      storage: true
      subresources: { status: {} }
      additionalPrinterColumns:
        - { name: Image, type: string, jsonPath: .spec.image }
        - { name: Ready, type: integer, jsonPath: .status.readyReplicas }
      schema:
        openAPIV3Schema:
          type: object
          required: [spec]
          properties:
            spec:
              type: object
              required: [image]
              properties:
                image: { type: string, minLength: 1 }
                replicas: { type: integer, minimum: 1, maximum: 20, default: 1 }
                port: { type: integer, minimum: 1, maximum: 65535, default: 8080 }
            status:
              type: object
              properties:
                observedGeneration: { type: integer, format: int64 }
                readyReplicas: { type: integer }
```
Áp CRD, tạo một `App` với `replicas: 50`. Ai từ chối, khi chưa có dòng mã nào chạy?

`apps.platform.acme.dev` trùng tên ngắn với nhóm `apps` có sẵn: gõ đủ `kubectl get apps.platform.acme.dev`.

## 2. Reconciler
Viết `AppResources` (hàm thuần + unit test) rồi `AppReconciler` theo [README §4.2](../README.md). Chạy từ IDE với kubeconfig của kind.

## 3. Phá
| Thao tác | Dự đoán | Thật | Giây |
| :--- | :--- | :--- | ---: |
| xóa Deployment | | | |
| `kubectl scale` Deployment con | | | |
| thêm nhãn vào Deployment con | | | |
| đổi `spec.image` của App | | | |
| tắt operator, xóa Service, bật lại | | | |
| xóa App | | | |

## 4. Đứng yên
In một dòng mỗi lần reconcile. Không đụng gì 2 phút: ____ lần. Thêm `lastReconciledAt` vào status: ____ lần.

## 5. Quyền
Viết Role tối thiểu cho operator ([CTR-14](../../14-config-secrets-rbac/README.md)): đúng 4 loại tài nguyên, không `*`.

## Kỳ vọng
Tắt–bật operator: Service trở lại *mà không ai báo* nó từng bị xóa. Đó là level-triggered.

## 🧹 Teardown
Xóa mọi `App` trước, rồi operator, rồi CRD: `kubectl delete apps.platform.acme.dev --all -A; kubectl delete crd apps.platform.acme.dev`

## Khi gặp lỗi
- Con không bị xóa theo cha: thiếu `ownerReference`, hoặc sai `uid`.
- Reconcile chạy liên tục: xem mục 4.
