# CTR-19 · Đáp án — CRD, controller, operator

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Helm/kro. (b) operator có sẵn (CloudNativePG). (c) cert-manager. (d) Helm. (e) operator, hoặc Crossplane/ACK.
</details>

### E2
<details><summary>Xem đáp án</summary>

Chỉ `serverSideApply`. `lastRun = now()` không tạo trùng nhưng làm đối tượng đổi mỗi lần → tự kích.
</details>

### E3
<details><summary>Xem đáp án</summary>

Watch báo Deployment bị xóa → informer ánh xạ ownerReference về `shop/orders` → vào hàng đợi → reconcile đọc App, apply Deployment → controller Deployment tạo ReplicaSet → pod → scheduler → kubelet. Status của App: 0 rồi 3.
</details>

### E4
<details><summary>Xem đáp án</summary>

`kubectl get ns X -o yaml` (conditions nêu loại còn lại), `kubectl api-resources --verbs=list --namespaced -o name | xargs -n1 kubectl get -n X --ignore-not-found`. Gỡ finalizer tay: tài nguyên ngoài (bucket, LB, đĩa) không được dọn, tiếp tục tốn tiền.
</details>

### E5
<details><summary>Xem đáp án</summary>

Sửa một trường operator *không* quản (nhãn thêm) thì được giữ; sửa trường nó quản thì bị kéo về.
</details>

### E6
<details><summary>Xem đáp án</summary>

`generation` chỉ tăng khi spec đổi: bằng nhau sau hai lần là đạt. Tăng thường do thứ tự danh sách không ổn định hoặc giá trị mặc định do API server điền khi dùng update thay vì apply.
</details>

### E7
<details><summary>Xem đáp án</summary>

Apply không xóa thứ bạn *thôi không apply*. Phải viết: `if (host == null) delete(ingress nếu có và do mình sở hữu)`.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Status đổi mỗi lần → sự kiện cập nhật App → reconcile → lại đổi. 40 vòng tự kích, mỗi vòng ~8 lần/giây. (Framework thường lọc theo `generation`; cấu hình hoặc event source ở đây đã bỏ lọc.)
2. Operator apply `replicas` = 3 với force; HPA đặt 7; mỗi reconcile kéo về 3. Trước 0.4 cũng có, nhưng hiếm nên không ai thấy: vòng lặp dày làm nó lộ ra.
3. Bỏ `lastReconciledAt` (hoặc chỉ ghi khi có thay đổi thật); không apply `replicas` khi có HPA; đọc Ingress qua informer có bộ lọc. Khuếch đại: `list` thẳng mọi namespace × 310/giây.
4. Test: đứng yên 60 giây, số reconcile ≤ một ngưỡng nhỏ. Cảnh báo tốc độ reconcile. Giới hạn tốc độ client. API Priority & Fairness để một client ồn không làm nghẽn mọi người.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Lưu được, không có gì xảy ra.
2. Edge: sai mãi; level: lần đọc sau tự đúng.
3. Khởi động lại, resync, lỗi giữa chừng, con/status đổi, đổi leader.
4. Con trong cluster; tài nguyên ngoài cluster.
5. Đọc status của spec cũ mà tưởng là của spec mới.
</details>
