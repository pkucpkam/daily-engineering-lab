# CTR-16 · Đáp án — Kustomize

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

`env` ghép theo `name`: `A=1, B=9, C=3`; 5 bản. Khác với values của Helm, nơi danh sách bị thay cả.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) strategic. (b) strategic với `readinessProbe: null`, hoặc JSON `remove`. (c) JSON6902; `args` là danh sách chuỗi nên strategic thay cả. (d) JSON6902 hoặc strategic với `target: { kind: Deployment }`; đơn giản hơn: `commonAnnotations`.
</details>

### E3
<details><summary>Xem đáp án</summary>

Hash mới → tên ConfigMap mới → tham chiếu trong Deployment đổi → ReplicaSet mới → rolling update. Tắt hash: apply thành công mà pod không đổi, và rollback không trả lại cấu hình.
</details>

### E4
<details><summary>Xem đáp án</summary>

`components/debug`, được cả hai overlay tham chiếu.
</details>

### E5
<details><summary>Xem đáp án</summary>

So bằng công cụ hiểu YAML (`dyff`) để bỏ qua thứ tự khóa.
</details>

### E6
<details><summary>Xem đáp án</summary>

Patch có `target` mà không khớp tài nguyên nào: tùy phiên bản có thể *không* báo lỗi. Kiểm trong CI rằng đầu ra có `priorityClassName`.
</details>

### E7
<details><summary>Xem đáp án</summary>

`kubectl kustomize` không kiểm schema: `imagee` đi qua. Cần `kubeconform -strict` hoặc `--dry-run=server`.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. ConfigMap cũ không còn trong git → prune xóa ngay sau khi đồng bộ.
2. Self-heal: trạng thái trong cluster khác git nên bị kéo về.
3. `git revert` → Argo CD dựng lại ConfigMap `7k2f9h` (hash tính từ nội dung nên *ra đúng tên cũ*) và Deployment cũ.
4. Tắt auto-sync của app trước; và giữ ConfigMap cũ: đánh dấu `argocd.argoproj.io/sync-options: Prune=false` rồi dọn theo lịch, hoặc `PruneLast=true` để ít nhất chờ rollout xong (không đủ cho undo sau đó 20 phút). Hai lỗi độc lập: prune sớm, và self-heal giằng với thao tác tay.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Để kiểm được, đọc được, và overlay chỉ là phần khác.
2. Strategic cho đa số; JSON6902 cho xóa, theo vị trí, nhiều đích.
3. Tự rollout; rollback có cấu hình cũ.
4. Đổi staging sẽ đổi prod ngoài ý muốn.
5. Chart bên ngoài thiếu tùy chọn mình cần.
</details>
