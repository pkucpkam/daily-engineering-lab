# CTR-11 · Bài tập — Service, Ingress & CNI

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Loại nào?
API nội bộ; Kafka 3 broker trong cluster; website công khai có 6 service; MQTT từ thiết bị ngoài; gọi `payments.partner.com` bằng tên nội bộ.

### E2. Đọc và tìm lỗi
```yaml
# Deployment: labels {app: cart, tier: web}, containerPort 8080 tên "http", app nghe 127.0.0.1:8080
# Service: selector {app: cart, tier: backend}, port 80, targetPort 8080
```
Hai lỗi. Lỗi nào lộ ra trước, bằng mã gì?

### E3. Mã lỗi
Ghép 404/502/503/504 tại ingress với: không có endpoint; truy vấn 90 giây; không luật nào khớp host; `targetPort` sai.

### E4. DNS
Từ namespace `shop` gọi `billing`, `billing.finance`, `api.github.com.` (có chấm cuối). Mỗi tên được phân giải thành gì?

## 🟡 L2 — Apply
### E5. Ingress + TLS
Làm [lab/](./lab/README.md).
- [ ] Hai service sau một host HTTPS; bảng "phá và tìm" 5 lỗi.

### E6. Kết nối dính
Đo phân bố request của client giữ kết nối tới 3 pod, rồi thêm 3 pod.
- [ ] Bảng số request mỗi pod trước/sau; sửa để lệch < 20%.

### E7. Service trỏ ra ngoài
Tạo Service không selector trỏ tới một server chạy trên host.
- [ ] Pod gọi được bằng tên nội bộ.

## 🔴 L3 — Deep
### E8. 1 trên 6 request lỗi
```text
Ingress: 502 ở 16,7% request tới /orders, đều đặn, mọi khung giờ, từ sau lần deploy "orders-worker" (thứ Ba)
$ kubectl get endpointslice -l kubernetes.io/service-name=orders
  10.244.1.5, 10.244.1.9, 10.244.2.3, 10.244.2.7, 10.244.3.4, 10.244.3.8
$ kubectl get deploy orders → 5/5 ready
Log ingress: connect() failed (111: Connection refused) while connecting to upstream 10.244.3.8:8080
```
1. Con số 16,7% nói gì? 2. Pod `10.244.3.8` là gì, lệnh nào xác nhận? 3. Vì sao readiness không loại nó? 4. Sửa ngay và sửa gốc.
- [ ] Giải thích được *vì sao từ thứ Ba*.

## 🏆 Challenge
Chuyển lab sang Gateway API, chia 95/5 giữa hai phiên bản.

---
➡️ Đáp án: [solutions.md](./solutions.md)
