# CTR-17 · Lab — HPA theo CPU và theo request/giây

> **Mục tiêu:** cùng app, cùng tải, hai tín hiệu; so kết quả.
> **Thời lượng:** 90 phút (cài Prometheus chiếm nhiều) · **Cấp:** L3
> ⚠️ **Chưa chạy kiểm chứng.**

## 1. Tính trước trên giấy
Trước khi dựng gì, viết chương trình 20 dòng mô phỏng HPA: mỗi 15 giây tính số bản theo công thức, pod mới có tác dụng sau 90 giây, tải nhảy 100 → 500 rps ở t=60. Vẽ sức chứa so với tải. Diện tích thiếu hụt là bao nhiêu request? Thử mục tiêu 50% và 80%.

## 2. Dựng
```bash
kubectl apply -f https://github.com/kubernetes-sigs/metrics-server/releases/latest/download/components.yaml
kubectl -n kube-system patch deploy metrics-server --type=json \
  -p '[{"op":"add","path":"/spec/template/spec/containers/0/args/-","value":"--kubelet-insecure-tls"}]'   # chỉ cho kind
helm repo add prometheus-community https://prometheus-community.github.io/helm-charts
helm install prom prometheus-community/prometheus -n monitoring --create-namespace
helm install adapter prometheus-community/prometheus-adapter -n monitoring -f adapter-values.yaml
```
`adapter-values.yaml`: `prometheus.url: http://prom-prometheus-server.monitoring.svc`, `prometheus.port: 80`, và luật ở [README §4.2](../README.md) đặt dưới `rules.custom`.

App: Spring Boot, endpoint `/io` ngủ 200 ms (giả DB), `server.tomcat.threads.max=20`, actuator Prometheus; pod có annotation `prometheus.io/scrape: "true"`, `prometheus.io/path`, `prometheus.io/port`. Request 250m.

Một pod chịu tối đa bao nhiêu rps? `20 ÷ 0,2 = 100`. Mục tiêu 60.
```bash
kubectl get --raw "/apis/custom.metrics.k8s.io/v1beta1/namespaces/default/pods/*/http_requests_per_second" | jq .
```
Lệnh này phải trả số trước khi tạo HPA.

## 3. Tải
k6 trong cluster: 50 rps trong 1 phút → 400 rps trong 5 phút → 50 rps trong 5 phút (`ramping-arrival-rate`).

## 4. So
**Dự đoán**: HPA theo CPU mục tiêu 65% có mở rộng không?

| | CPU | rps |
| :--- | ---: | ---: |
| Số bản lớn nhất | | |
| Thời gian từ lúc tải tăng tới khi đủ bản | | |
| p99 lúc cao điểm | | |
| Request lỗi/quá hạn | | |

## 5. Kafka lag (tùy chọn)
KEDA + `ScaledObject` ở README §4.3. Đẩy 200.000 message; quan sát số bản dừng ở số partition.

## Kỳ vọng
Với `/io`, CPU gần như không tăng nên HPA theo CPU phản ứng yếu hoặc không phản ứng; theo rps lên khoảng 7 bản (400/60).

## 🧹 Teardown
`kind delete cluster`

## Khi gặp lỗi
- `<unknown>`: chờ 1–2 phút; rồi kiểm metrics-server, request CPU.
- custom metric rỗng: nhãn `namespace`/`pod` trong Prometheus có tên khác (`kubernetes_pod_name`); sửa `overrides`.
