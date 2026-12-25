# CTR-18 · Đáp án — Debug Kubernetes

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

`describe pod`; `describe pod` (đọc thông báo kéo image); `logs --previous`; `describe pod` (Readiness probe failed); `describe pod` (tên khóa thiếu); `describe rs`.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) `command` sai. (b) bị SIGKILL mà không phải OOM: liveness hoặc quá grace period. (c) vượt limit bộ nhớ. (d) tiến trình chính kết thúc bình thường: chạy nền rồi thoát, hoặc nên là Job. (e) lỗi app.
</details>

### E3
<details><summary>Xem đáp án</summary>

Không: ổ thuộc một AZ. Node mới phải *cùng AZ với ổ* và đủ bộ nhớ. Hai node "volume conflict" có thể đủ RAM nhưng sai AZ; ba node "Insufficient memory" có thể đúng AZ.
</details>

### E4
<details><summary>Xem đáp án</summary>

Sai cổng/app nghe 127.0.0.1; NetworkPolicy hoặc CNI; sai tên/namespace hoặc CoreDNS; Service không có endpoint (trả lời bởi proxy ở giữa).
</details>

### E5
<details><summary>Xem đáp án</summary>

1. Thụt sai: `selector` không khớp nhãn template → API từ chối. 2. Request 64 CPU → Pending. 3. Khóa Secret sai → CreateContainerConfigError. 4. `command` thoát ngay → CrashLoop exit 0. 5. Readiness sai cổng → Running 0/1. 6. Selector Service sai → pod khỏe, endpoint rỗng.
</details>

### E6
<details><summary>Xem đáp án</summary>

`kubectl debug … --target=app`, `ss -tlnp`, `kill -3 1` rồi `kubectl logs`. Nếu `kill` báo không có quyền: container debug chạy khác UID; root thường được, trừ khi profile hạn chế.
</details>

### E7
<details><summary>Xem đáp án</summary>

1: `--dry-run=server`. 2: chính sách giới hạn request. 3, 6: script đối chiếu tham chiếu (kube-linter có luật cho Service không khớp). 5: kube-linter bắt một phần. 4: chỉ thấy lúc chạy.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Readiness do **kubelet trên cùng node** gọi: đường node-7 → pod trên node-7 vẫn thông. Nó không kiểm được đường từ node khác.
2. Mạng *giữa các node* (CNI) của node-7: cùng node thì 200, khác node thì timeout; và `calico-node` trên node-7 không Ready.
3. `kubectl cordon node-7` rồi xóa pod đó để nó sang node khác. (Không `drain` vội nếu còn pod quan trọng.)
4. Giữ taint cho tới khi CNI sẵn sàng (nhiều CNI hỗ trợ sẵn); cảnh báo DaemonSet hệ thống không Ready; kiểm tra chéo node định kỳ (goldpinger).
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Xem sơ đồ §2.
2. OOMKilled hoặc bị giết do lý do khác; trường `lastState.terminated.reason`.
3. Đếm từng nhóm node theo lý do, tổng bằng số node.
4. Tới nơi không ai nghe; gói bị bỏ; DNS.
5. Mạng, (với `--target`) không gian tiến trình, và qua đó hệ tệp `/proc/1/root`.
</details>
