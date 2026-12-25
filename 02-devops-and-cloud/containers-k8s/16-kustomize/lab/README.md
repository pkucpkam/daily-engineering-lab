# CTR-16 · Lab — Cùng app, viết bằng Kustomize

> **Mục tiêu:** viết lại `orders` của [CTR-15](../../15-helm/lab/README.md) và so hai cách bằng số.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Bước 1–4 chỉ cần `kubectl`.

## 1. Base
Lấy YAML thật, không template: chép `out-prod.yaml` của lab Helm, xóa nhãn của Helm. Thành `base/deployment.yaml`, `base/service.yaml`, `base/application.yml`, và `kustomization.yaml` như [README §4.2](../README.md).
```bash
kubectl kustomize base
```

## 2. Ba overlay
Cùng bảng giá trị ở lab Helm. Mỗi overlay **dưới 30 dòng**.

## 3. So
```bash
for e in dev staging prod; do kubectl kustomize overlays/$e > k-$e.yaml; done
diff k-dev.yaml k-prod.yaml
diff ../15-helm/lab/out-prod.yaml k-prod.yaml
```

| | Helm | Kustomize |
| :--- | ---: | ---: |
| Dòng phải viết cho 1 service, 3 môi trường | | |
| Dòng thêm cho service thứ 2 | | |
| Thời gian để đồng đội hiểu overlay prod | | |
| Sửa `securityContext` cho cả hai service: số file | | |

**Dự đoán** trước: ở service thứ mấy thì Helm bắt đầu rẻ hơn?

## 4. Hash
Đổi một dòng `application.yml`, build lại, `diff`. Bao nhiêu chỗ đổi? Rồi thêm `disableNameSuffixHash: true` và làm lại.

## 5. Apply (cần cluster)
```bash
kubectl create ns shop-dev; kubectl apply -k overlays/dev
```
Đổi cấu hình, apply, `kubectl get rs,cm`. `rollout undo`: cấu hình cũ có trở lại không? Xóa `service.yaml` khỏi `resources` rồi apply: Service còn trong cluster không?

## 6. Cố ý sai
Đổi `name: app` thành `name: api` trong patch của prod. Build có lỗi không? Apply có lỗi không, thông báo gì?

## Kỳ vọng
Bước 5: Service *vẫn còn*. Bước 6: build không báo gì, apply mới báo thiếu `image`.

## 🧹 Teardown
`kubectl delete ns shop-dev`

## Khi gặp lỗi
- `security; file is not in or below`: Kustomize không cho đọc file ngoài thư mục gốc; đặt file vào base.
