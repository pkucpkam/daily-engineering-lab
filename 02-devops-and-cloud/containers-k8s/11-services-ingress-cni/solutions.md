# CTR-11 · Đáp án — Service, Ingress & CNI

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

ClusterIP; headless + StatefulSet; ClusterIP cho 6 service + một ingress/gateway; LoadBalancer (TCP, không phải HTTP); ExternalName (chú ý: TLS và header `Host` theo tên gốc có thể không khớp).
</details>

### E2
<details><summary>Xem đáp án</summary>

(1) `tier` không khớp → 0 endpoint → **503** trước. Sửa xong mới lộ (2): nghe `127.0.0.1` → connection refused → **502**.
</details>

### E3
<details><summary>Xem đáp án</summary>

503; 504; 404; 502.
</details>

### E4
<details><summary>Xem đáp án</summary>

`billing.shop.svc.cluster.local`; `billing.finance.svc.cluster.local`; đúng tên đó, không thử hậu tố nào.
</details>

### E5
<details><summary>Xem đáp án</summary>

Lỗi khó nhất thường là `ingressClassName` sai: không event, không log, chỉ có 404.
</details>

### E6
<details><summary>Xem đáp án</summary>

Trước khi sửa: 3 pod mới gần như 0 request. Sửa: đóng kết nối định kỳ, hoặc headless + cân bằng client. "Tăng số kết nối" chỉ làm giảm triệu chứng.
</details>

### E7
<details><summary>Xem đáp án</summary>

EndpointSlice phải có nhãn `kubernetes.io/service-name` đúng tên Service, và không được dùng địa chỉ loopback.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. 1/6: một trong *sáu* endpoint hỏng hoàn toàn, chọn đều.
2. `kubectl get pod -A -o wide | grep 10.244.3.8` → pod `orders-worker`: cùng nhãn khớp selector của Service `orders`. Deployment orders có 5 pod mà Service có 6 endpoint: manh mối nằm ở chỗ lệch đó.
3. Worker không mở cổng 8080 và không khai readiness → mặc định là Ready ngay khi chạy.
4. Ngay: đổi nhãn của worker (label trong template; selector của Deployment bất biến nên phải tạo lại). Gốc: selector của Service gồm cả `app.kubernetes.io/component: api`; kiểm tra trong CI rằng selector chỉ khớp một workload.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Trong luật kernel của mọi node.
2. Cân bằng lúc mở kết nối; client giữ kết nối cũ.
3. Xem §3.5.
4. Nối thất bại; không endpoint; quá thời gian.
5. Danh sách IP pod thay vì một VIP; hệ có danh tính và client tự cân bằng.
</details>
