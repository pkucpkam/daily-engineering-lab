# CTR-13 · Đáp án — Storage

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Còn. (b) Còn, PVC không bị xóa. (c) Còn. (d) PVC `Terminating` nhưng còn tới khi pod nhả; pod vừa mất thì PVC và ổ bị xóa, pod sinh lại nhận ổ trống. (e) **Mất.**
</details>

### E2
<details><summary>Xem đáp án</summary>

`emptyDir` (hoặc PVC nếu tải lại quá lâu); S3; ổ khối RWO; ConfigMap; RWX (NFS/EFS).
</details>

### E3
<details><summary>Xem đáp án</summary>

1 node: được, RWO tính theo *node*. 3 node: chỉ các pod cùng node với pod đầu tiên chạy, còn lại kẹt. kind một node che mất lỗi này.
</details>

### E4
<details><summary>Xem đáp án</summary>

`WaitForFirstConsumer` chưa có pod (bình thường); StorageClass không tồn tại hoặc không có mặc định; driver lỗi (quota, IAM). `kubectl describe pvc` → Events nói rõ.
</details>

### E5
<details><summary>Xem đáp án</summary>

Trong kind, ổ là thư mục trên node: xóa cluster là mất hết, đừng dùng để kết luận về độ bền.
</details>

### E6
<details><summary>Xem đáp án</summary>

Quên gỡ `claimRef` thì PV đứng `Released`, PVC mới đứng `Pending` và *không có lỗi rõ ràng*.
</details>

### E7
<details><summary>Xem đáp án</summary>

Provisioner mặc định của kind không hỗ trợ mở rộng: `allowVolumeExpansion` không có, API từ chối. Đó cũng là một kết quả đúng.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Không liên lạc được kubelet nên không biết container đã dừng chưa. Tạo `pg-0` thứ hai có thể thành hai tiến trình cùng ghi.
2. `--force` chỉ xóa *object* trong API, không dừng tiến trình. Nếu node còn sống mà chỉ đứt mạng thì có hai PostgreSQL. May: ổ EBS chỉ gắn được một node, nên lớp dưới đã chặn.
3. Ổ ở AZ 1a, chỉ node 1a gắn được. Có node 1a rồi thì ổ vẫn đang gắn vào node cũ.
4. Xác nhận node *đã tắt thật* ở phía cloud (dừng instance) → taint `node.kubernetes.io/out-of-service=nodeshutdown:NoExecute` → K8s xóa pod và tháo ổ → bảo đảm có node ở 1a → pod chạy, PostgreSQL phục hồi WAL → kiểm dữ liệu. Phải xác nhận: instance cũ không còn chạy.
5. Sao chép ở tầng DB: ≥ 2 bản, mỗi bản một ổ, khác AZ, có bộ điều khiển tự chuyển primary (CloudNativePG, Patroni, hoặc RDS Multi-AZ). Dời ổ không phải chiến lược sẵn sàng cao.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. PVC nêu StorageClass → driver tạo PV + ổ.
2. `Delete` (mặc định khi cấp phát động) và `Retain`.
3. Hai máy cùng ghi một hệ tệp không có điều phối thì hỏng.
4. `WaitForFirstConsumer` chưa có pod dùng.
5. Ảnh ổ tại một thời điểm, nhất quán kiểu mất điện; backup DB phục hồi được về một thời điểm bất kỳ và kiểm được nội dung.
</details>
