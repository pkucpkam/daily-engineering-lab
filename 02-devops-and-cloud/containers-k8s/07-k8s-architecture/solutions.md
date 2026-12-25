# CTR-07 · Đáp án — Kiến trúc Kubernetes

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) scheduler; (b) containerd, theo yêu cầu của kubelet; (c) Deployment controller; (d) API server; (e) etcd, qua API server; (f) EndpointSlice controller.
</details>

### E2
<details><summary>Xem đáp án</summary>

1: controller manager không chạy. 2: quota, admission webhook, ServiceAccount không tồn tại; xem event của *ReplicaSet*, không phải của pod. 3: scheduler, hoặc không node nào đủ điều kiện. 4: kéo image, volume, CNI. 5: readiness probe.
</details>

### E3
<details><summary>Xem đáp án</summary>

Spec vẫn nói 3 bản, nên pod mới được tạo ngay: đúng ý khi muốn restart, vô ích khi muốn giảm. Restart đúng cách: `kubectl rollout restart`, thay lần lượt và tôn trọng readiness.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) Bình thường. (b) Pod mới kẹt `Pending`; bản cũ vẫn phục vụ nhờ rolling update. (c) Số mong muốn tăng nhưng pod mới `Pending`. (d) Kubelet khởi động lại tại chỗ, không cần scheduler.
</details>

### E5
<details><summary>Xem đáp án</summary>

Bước 2 và 3 không có event; bằng chứng là `metadata.creationTimestamp` và `managedFields`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Hay sai nhất: tắt controller manager rồi xóa pod. Pod biến mất và *không* quay lại, vì không ai so mong muốn với thực tế.
</details>

### E7
<details><summary>Xem đáp án</summary>

Mỗi lần apply kéo về số trong file, HPA đẩy lên lại. Xóa `replicas` khỏi file. Lần đầu xóa bằng client-side apply có thể đưa về 1: chuyển quyền quản lý trường bằng server-side apply trước.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Node bị thay → pod webhook mất → webhook không có endpoint → mọi lần tạo pod cần hỏi nó đều lỗi → ReplicaSet không tạo được pod.
2. Pod hiện `Pending` chứ không phải bị chặn tạo, tức là đã qua admission; kẹt ở lập lịch. Xem `kubectl describe pod policy-0`: thường là PVC gắn với AZ/node cũ, hoặc không đủ tài nguyên. Nếu webhook chặn cả namespace của chính nó thì còn tệ hơn: không bao giờ tạo lại được.
3. Đặt tạm `failurePolicy: Ignore`, hoặc xóa `ValidatingWebhookConfiguration` (lưu bản sao trước). Rủi ro: trong lúc đó chính sách bảo mật không được kiểm; ghi lại những gì được tạo và quét lại sau.
4. ≥ 2 bản trải node, có PodDisruptionBudget; loại trừ `kube-system` và namespace của chính nó; cảnh báo khi webhook không có endpoint; cân nhắc `ValidatingAdmissionPolicy` có sẵn trong API server, không cần pod nào.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Xem §3.3.
2. Nó chỉ gán node cho pod mới; pod đang chạy không cần nó.
3. So toàn bộ trạng thái rồi sửa phần khác; chịu được mất sự kiện và chạy lại.
4. Mất đa số: chỉ dừng ghi, phục hồi thì chạy tiếp. Mất dữ liệu: quên hết khai báo.
5. ~40 giây để đánh dấu + 300 giây chịu đựng + thời gian khởi động.
</details>
