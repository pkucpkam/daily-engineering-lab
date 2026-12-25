# CTR-15 · Lab — Một chart cho mọi microservice

> **Mục tiêu:** chart tối thiểu cho Project 1, dùng cho hai service và ba môi trường.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Bước 1–3 chỉ cần `helm`, không cần cluster.

## 1. Khung
Tự tạo thư mục, *không* dùng `helm create`:
```yaml
# microservice/Chart.yaml
apiVersion: v2
name: microservice
description: Chart chung cho service Spring Boot
type: application
version: 0.1.0
```
Chép `deployment.yaml`, `_helpers.tpl`, `values.yaml` từ [README §4.2](../README.md). Tự viết `service.yaml`, `configmap.yaml` (từ `.Values.config`), `hpa.yaml` (chỉ khi `autoscaling.enabled`).

## 2. Values
Sáu file: `orders/values.yaml`, `orders/values-{dev,staging,prod}.yaml`, tương tự `billing`.

| | dev | staging | prod |
| :--- | :--- | :--- | :--- |
| bản | 1 | 2 | HPA 3–12 |
| bộ nhớ | 512Mi | 768Mi | 768Mi |
| `SPRING_PROFILES_ACTIVE` | dev | staging | prod |

## 3. Render và so
```bash
for e in dev staging prod; do
  helm template orders ./microservice -f orders/values.yaml -f orders/values-$e.yaml --set image.tag=1.0.0 > out-$e.yaml
done
diff out-dev.yaml out-prod.yaml
helm template orders ./microservice -f orders/values.yaml        # thiếu tag: phải báo lỗi có nghĩa
```
**Dự đoán** số dòng khác nhau trước khi `diff`: ______. Khác *ngoài* ý muốn dòng nào?

## 4. Cài
```bash
helm upgrade --install orders ./microservice -n shop-dev --create-namespace \
  -f orders/values.yaml -f orders/values-dev.yaml --set image.repository=hashicorp/http-echo --set image.tag=1.0 --atomic --timeout 2m
```
(Image thay thế để thử; app của Project 1 khi có.)

| Thử | Kỳ vọng | Kết quả |
| :--- | :--- | :--- |
| đổi một giá trị `config`, upgrade | pod được thay | |
| bỏ dòng `checksum/config`, làm lại | pod **không** đổi | |
| `image.tag=nope` với `--atomic` | tự quay lại sau 2 phút | |
| `helm rollback orders 1` | revision *mới*, nội dung cũ | |

## 5. Hai service
Cài `billing` cùng chart. Thêm `securityContext` vào chart một lần, upgrade cả hai: đếm số file phải sửa.

## Kỳ vọng
Sửa một file cho mọi service, thay vì 24.

## 🧹 Teardown
`helm uninstall orders billing -n shop-dev; kubectl delete ns shop-dev`

## Khi gặp lỗi
- `mapping values are not allowed`: thụt dòng; `helm template --debug` in cả phần hỏng.
- `field is immutable`: đã đổi `selectorLabels`; phải xóa Deployment.
