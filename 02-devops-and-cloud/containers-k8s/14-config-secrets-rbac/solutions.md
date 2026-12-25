# CTR-14 · Đáp án — Config, Secret, RBAC

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

ConfigMap/env; Secret/file; Secret kiểu `kubernetes.io/tls`/file; ConfigMap mount file + app đọc lại; Secret/file.
</details>

### E2
<details><summary>Xem đáp án</summary>

Hai: `list secrets` trả về cả nội dung; và tạo Deployment có pod gắn Secret rồi gửi ra ngoài. (Log thì không đọc được vì không có `pods/log`.)
</details>

### E3
<details><summary>Xem đáp án</summary>

Role+RoleBinding: một ns. ClusterRole+RoleBinding: một ns. ClusterRole+ClusterRoleBinding: cả cluster. Role+ClusterRoleBinding: không hợp lệ.
</details>

### E4
<details><summary>Xem đáp án</summary>

`echo` thêm `\n`. Nhìn bằng mắt không thấy; `kubectl get secret X -o jsonpath='{.data.password}' | base64 -d | xxd` thấy `0a`.
</details>

### E5
<details><summary>Xem đáp án</summary>

Hay thiếu nhất: `watch` cho `rollout status`; `get` cho `apply`. Thêm từng cái theo thông báo lỗi, đừng thêm `*`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Tạo Deployment chạy `busybox` với `envFrom.secretRef`, `command: env`, rồi `kubectl logs`. Giảm thiểu: namespace riêng cho bí mật quan trọng; admission policy chỉ cho image từ registry của mình; GitOps + review thay cho CI trực tiếp.
</details>

### E7
<details><summary>Xem đáp án</summary>

Tên ConfigMap mới cho mỗi nội dung. Sửa tại chỗ + `rollout restart` thì rollout được nhưng `undo` không trả lại nội dung cũ.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Plugin lỗi → chạy mã trong pod web → đọc token `default` gắn sẵn → token có quyền đọc Secret toàn cluster nhờ binding tạm quên xóa → sang payments.
2. Một Secret loại `service-account-token` sống lâu của `deployer` nằm trong danh sách vừa đọc.
3. Xóa binding `tmp-debug` → vô hiệu token `deployer` (xóa Secret token, tạo lại SA) → cô lập pod web và pod alpine bằng NetworkPolicy, giữ lại để điều tra → xoay *mọi* bí mật mà `list` đã trả về (mọi namespace có 200 trong audit log), ưu tiên payments → xem log kho dữ liệu, CloudTrail. Đừng xóa pod ngay: mất dấu vết.
4. (i) Không gắn quyền cho SA `default`, và `automountServiceAccountToken: false`: chặn ngay bước đầu. (ii) Không dùng token sống lâu. (iii) Rà soát ClusterRoleBinding định kỳ; binding tạm có hạn. (iv) NetworkPolicy chặn pod web gọi API server và payments. Kèm: vá plugin.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Tạo pod, `pods/exec`, đọc etcd/backup, git, root trên node (bốn trong số này).
2. Dùng qua biến môi trường hoặc `subPath`.
3. Quyền định nghĩa chung, chỉ có hiệu lực trong namespace đó.
4. Tạo được pod là gắn được Secret.
5. Access key AWS dài hạn trong pod.
</details>
