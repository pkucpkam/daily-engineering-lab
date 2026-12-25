# CTR-12 · Bài tập — NetworkPolicy

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Ai vào được?
Namespace có hai policy cùng chọn `app: api`: P1 cho `app: web`; P2 cho `app: admin`. Pod `web`, `admin`, `blog`: ai gọi được `api`? Ai gọi được `db` (không policy nào chọn)?

### E2. VÀ hay HOẶC
Viết `from` cho: "Prometheus trong namespace monitoring". Rồi viết bản sai thường gặp, và nói nó mở cho ai.

### E3. Cổng
Service `api`: `port: 80, targetPort: 8080`. Luật ghi cổng nào?

### E4. Chẩn đoán nhanh
(a) `no such host`; (b) refused; (c) timeout bằng tên lẫn IP; (d) timeout bằng tên, IP chạy. Mỗi cái nghi gì?

## 🟡 L2 — Apply
### E5. Ba service
Làm [lab/](./lab/README.md).
- [ ] Ma trận 4×3 khớp hoàn toàn.

### E6. Ra ngoài có chọn lọc
`payment` chỉ được gọi một đối tác ở `203.0.113.0/24:443`, DNS và DB.
- [ ] Metadata cloud bị chặn, có phép thử.

### E7. Kiểm thử tự động
Viết Job thử ma trận từ E5.
- [ ] Đỏ khi *mở thừa*, không chỉ khi chặn nhầm.

## 🔴 L3 — Deep
### E8. Chỉ job cuối tháng hỏng
```text
12/11 áp default-deny + luật cho 9 service, mọi thứ xanh 18 ngày
30/11 23:00 invoice-batch (CronJob, nhãn app=batch) → timeout tới api:8080 và tới SFTP đối tác
Người trực: kubectl delete netpol --all -n finance → batch chạy → quên tạo lại
09/12 rà soát phát hiện namespace finance mở toang 9 ngày
```
1. Vì sao 18 ngày không ai thấy? 2. Người trực nên làm gì, viết đúng YAML. 3. Vì sao xóa rồi không tự quay lại? Cơ chế nào sẽ khôi phục? 4. Thay đổi quy trình đưa policy vào.
- [ ] YAML tạm có phạm vi hẹp nhất có thể.

## 🏆 Challenge
Dùng Cilium: cho `payment` ra ngoài theo *tên miền* thay vì IP; giải thích nó cần nhìn thấy DNS như thế nào.

---
➡️ Đáp án: [solutions.md](./solutions.md)
