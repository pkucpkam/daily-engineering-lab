# IAC-04 · Bài tập — Multi-environment

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Cắt ở đâu?
Xếp vào tầng network, data hoặc app: RDS, ALB, NAT, ASG, SG của DB, bucket ảnh sản phẩm, bucket chứa file tạm, Route 53 zone, alarm p99 của app.

### E2. Bố cục nào
(a) 2 dev, 3 môi trường, 60 resource; (b) mỗi PR một môi trường xem trước; (c) 35 khách, mỗi khách một bản; (d) thử nghiệm cuối tuần.

### E3. Sự cố nào bị chặn?
Với từng biện pháp (thư mục riêng, account riêng, `allowed_account_ids`, tách tầng, ghim `ref`), kể một sự cố nó chặn và một sự cố nó *không* chặn.

### E4. Đọc `key`
`envs/staging/app/backend.tf` có `key = "prod/app/terraform.tfstate"`. Lần `plan` đầu tiên ở staging in ra gì?

## 🟡 L2 — Apply
### E5. Layout cho Project 2
Làm [lab bước 1–2](./lab/README.md).
- [ ] Sơ đồ state, bảng "ai được apply gì", bảng khác biệt giữa các môi trường kèm lý do.

### E6. Promote và lùi
Làm lab bước 3.
- [ ] Mỗi lần promote là một commit một dòng; lùi được bằng `git revert`.

### E7. Kiểm tra backend key
Viết script CI: `key` phải bằng `<env>/<tầng>/terraform.tfstate` theo đường dẫn.
- [ ] Có một ca lỗi cố ý bị bắt.

## 🔴 L3 — Deep
### E8. Đổi CIDR
```text
PR #310 (tầng network): đổi subnet app 10.0.10.0/24 → 10.0.16.0/20 vì hết IP
Plan dev:  -/+ 2 subnet. Apply dev: OK (dev app đang tắt)
Plan prod: -/+ 2 subnet. Đã duyệt vì "giống hệt dev"
Apply prod: Still destroying... [19m50s] → DependencyViolation
```
1. Vì sao dev chạy được mà prod không? 2. Vì sao plan không cảnh báo? 3. Prod đang ở trạng thái nào, có gián đoạn không? 4. Viết lại thành chuỗi PR an toàn.
- [ ] Mỗi PR có thể dừng ở đó vô thời hạn mà hệ vẫn chạy.

## 🏆 Challenge
Tạo môi trường tạm theo PR bằng workspace, tự xóa khi PR đóng hoặc sau 8 giờ.

---
➡️ Đáp án: [solutions.md](./solutions.md)
