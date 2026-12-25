# CTR-14 · Bài tập — Config, Secret, RBAC

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. ConfigMap hay Secret, env hay file?
URL của DB; mật khẩu DB; chứng chỉ TLS; mức log cần đổi không restart; khóa API đối tác.

### E2. Đọc quyền
```yaml
rules:
  - { apiGroups: [""], resources: [pods, secrets], verbs: [list] }
  - { apiGroups: [apps], resources: [deployments], verbs: [create] }
```
Danh tính này đọc được mật khẩu bằng mấy cách?

### E3. Phạm vi
Kết quả của bốn cách ghép Role/ClusterRole với RoleBinding/ClusterRoleBinding? Cách nào không hợp lệ?

### E4. Vì sao sai?
`echo "s3cret" | base64` → dán vào `data:`; app báo sai mật khẩu.

## 🟡 L2 — Apply
### E5. CI chỉ vào dev
Làm [lab/](./lab/README.md).
- [ ] Bảng `can-i` 10 dòng khớp dự đoán.

### E6. Đi đường vòng
Với đúng Role của lab, đọc một Secret trong `dev` mà không có quyền `secrets`.
- [ ] Làm được; đề xuất biện pháp giảm thiểu.

### E7. Cấu hình có phiên bản
Đổi một giá trị cấu hình sao cho tự rollout và rollback được.
- [ ] `rollout undo` trả lại *cả* cấu hình cũ.

## 🔴 L3 — Deep
### E8. Audit log lúc 03:00
```text
03:02 user=system:serviceaccount:web:default verb=list resource=secrets ns=web        200
03:02 user=system:serviceaccount:web:default verb=list resource=secrets ns=payments   200
03:04 user=system:serviceaccount:payments:deployer verb=create resource=pods ns=payments 201  image=alpine
Pod "web-7c…" (ns web) chạy WordPress có plugin lỗi thời. RoleBinding cũ: ClusterRoleBinding "tmp-debug" → default (web), ClusterRole view-secrets
```
1. Dựng lại đường tấn công. 2. Kẻ đó thành `payments:deployer` bằng cách nào? 3. 30 phút đầu làm gì, theo thứ tự? 4. Bốn lớp phòng thủ đã thiếu, xếp theo hiệu quả.
- [ ] Danh sách bí mật phải xoay có lý do.

## 🏆 Challenge
Cài ESO với một kho giả (Vault dev), đổi bí mật ở kho, đo thời gian tới khi pod dùng giá trị mới.

---
➡️ Đáp án: [solutions.md](./solutions.md)
