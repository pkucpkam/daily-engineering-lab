# CICD-11 · Bài tập — GitOps

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đoán kết quả
`automated: { prune: false, selfHeal: false }`. Chuyện gì xảy ra khi: (a) ai đó `kubectl scale` (git có `replicas`); (b) xóa file Service khỏi git; (c) đổi image trong git; (d) `kubectl create configmap x`?

### E2. Hai trạng thái
Cho ví dụ cụ thể của: Synced+Healthy, Synced+Degraded, OutOfSync+Healthy.

### E3. Đẩy hay kéo
So kubeconfig trong CI với Argo CD ở ba điểm: bí mật ở đâu, phát hiện lệch, dựng lại cluster.

### E4. Bí mật
Trong ba cách ở §3.5, cách nào: (a) đổi mật khẩu không cần commit; (b) không cần hệ ngoài nào; (c) đọc được diff của khóa nào đổi?

## 🟡 L2 — Apply
### E5. Argo CD trên kind
Làm [lab/](./lab/README.md).
- [ ] Bảng 6 thao tác phá và phản ứng, có thời gian.

### E6. Promote
Dựng luồng dev → staging → prod bằng PR; cùng digest.
- [ ] `git log` trả lời được "ai đưa bản này lên prod, khi nào".

### E7. Rollback
Deploy bản hỏng, quay lại bằng `git revert`; rồi thử bằng `kubectl rollout undo`.
- [ ] So thời gian; giải thích cách thứ hai thất bại.

## 🔴 L3 — Deep
### E8. PR dọn thư mục xóa production
```text
PR "refactor: gộp overlays": đổi apps/orders/overlays/prod → envs/prod/orders, sửa 11/12 Application
10:01 merge · 10:02 Application "billing-prod" vẫn trỏ đường dẫn cũ, trong đó còn đúng 1 file (README + kustomization rỗng tài nguyên gần hết)
10:02 sync billing-prod: pruned 9 resources (Deployment, Service, Ingress, PVC billing-files, …)
StorageClass reclaimPolicy: Delete
```
1. Vì sao `allowEmpty: false` không cứu? 2. Điều gì cứu được, điều gì mất hẳn? 3. Khôi phục theo thứ tự. 4. Bốn rào chắn, từ PR tới cluster.
- [ ] Mỗi rào chắn nói rõ chặn ở bước nào.

## 🏆 Challenge
ApplicationSet với generator pull request: mỗi PR một namespace xem thử, tự dọn.

---
➡️ Đáp án: [solutions.md](./solutions.md)
