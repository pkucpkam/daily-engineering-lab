# CTR-16 · Bài tập — Kustomize

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đoán đầu ra
Base: container `app`, env `[A=1, B=2]`, 2 bản. Patch strategic: container `app`, env `[B=9, C=3]`; `replicas: 5`. Kết quả?

### E2. Patch nào?
(a) đổi giới hạn bộ nhớ; (b) xóa `readinessProbe`; (c) đổi tham số thứ hai trong `args`; (d) thêm annotation cho *mọi* Deployment.

### E3. Hash
Đổi một ký tự trong `application.yml`. Kể chuỗi việc xảy ra tới khi pod mới chạy. `generatorOptions.disableNameSuffixHash: true` làm mất gì?

### E4. Tổ chức
"dev và staging cần thêm sidecar debug, prod thì không." Đặt ở đâu?

## 🟡 L2 — Apply
### E5. Viết lại chart
Làm [lab/](./lab/README.md).
- [ ] `diff` với bản render của Helm chỉ còn khác nhãn/tên có giải thích.

### E6. Vá chart ngoài
Render một chart công khai, thêm `priorityClassName` và xóa một tài nguyên thừa.
- [ ] Nâng phiên bản chart mà patch vẫn khớp, hoặc CI báo khi không khớp.

### E7. Kiểm trong CI
Script build mọi overlay, kiểm schema, in diff so với nhánh main.
- [ ] Bắt được lỗi gõ `imagee`.

## 🔴 L3 — Deep
### E8. Rollback mà app không lên
```text
14:00 deploy 1.5.0 kèm sửa application.yml (hash cũ 7k2f9h → mới m4t8bb), Argo CD prune=true
14:20 lỗi → kubectl rollout undo
14:21 pod: CreateContainerConfigError: configmap "orders-config-7k2f9h" not found
14:24 Argo CD tự đồng bộ: Deployment về lại 1.5.0
```
1. Vì sao mất ConfigMap? 2. Vì sao 14:24? 3. Quay lại đúng cách trong hệ này là gì? 4. Muốn `rollout undo` khẩn cấp vẫn dùng được thì cần gì?
- [ ] Phân biệt hai lỗi độc lập.

## 🏆 Challenge
Viết generator bằng KRM function (container) sinh ServiceMonitor cho mọi Service có nhãn nhất định.

---
➡️ Đáp án: [solutions.md](./solutions.md)
