# CTR-19 · Bài tập — CRD, controller, operator

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Helm, kro, hay operator?
(a) gộp Deployment + Service cho 3 đội; (b) PostgreSQL có failover và backup; (c) tự gia hạn chứng chỉ; (d) cài Grafana một lần; (e) tạo bucket S3 cho mỗi `App`, xóa theo.

### E2. Idempotent?
Đoạn nào an toàn khi chạy hai lần: `create(deploy)`; `serverSideApply(deploy)`; `replicas = replicas + 1`; `s3.createBucket(name + random)`; `status.lastRun = now()`.

### E3. Kể chuỗi
Ai đó `kubectl delete deploy orders`. Kể từng bước tới khi pod chạy lại.

### E4. Kẹt
Namespace `Terminating` 2 ngày. Hai lệnh để tìm nguyên nhân; vì sao xóa tay finalizer nguy hiểm?

## 🟡 L2 — Apply
### E5. Operator App
Làm [lab/](./lab/README.md).
- [ ] 6 thao tác phá, tự phục hồi đúng như dự đoán.

### E6. Hai lần
Unit test: `AppResources.deployment(app)` gọi hai lần cho kết quả bằng nhau; reconcile lần hai không sinh thay đổi.
- [ ] Kiểm bằng `metadata.generation` của Deployment.

### E7. Thêm trường
Thêm `spec.host` → tạo Ingress; bỏ `host` → *xóa* Ingress.
- [ ] Nhánh xóa có test. (Đây là phần hay bị quên.)

## 🔴 L3 — Deep
### E8. Operator làm nghẽn API server
```text
Sau bản operator 0.4: reconcile 0,2/s → 310/s, 40 App. API server p99 20 ms → 1,8 s, mọi kubectl chậm
Diff 0.4: status thêm "lastReconciledAt"; reconcile đọc Ingress bằng client.list() thẳng API, mọi namespace
HPA của 12 App: replicas nhấp nháy 3 ↔ 7 mỗi vài giây
```
1. Giải thích con số 310/s. 2. Giải thích nhấp nháy. 3. Ba sửa đổi. 4. Test hoặc cảnh báo nào chặn được trước khi phát hành?
- [ ] Phân biệt hai lỗi độc lập và một yếu tố khuếch đại.

## 🏆 Challenge
Thêm finalizer quản một tài nguyên ngoài (file trên MinIO); giết operator giữa lúc dọn; chứng minh không rò, không kẹt.

---
➡️ Đáp án: [solutions.md](./solutions.md)
