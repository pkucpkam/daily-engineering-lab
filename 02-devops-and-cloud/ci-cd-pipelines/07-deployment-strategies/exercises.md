# CICD-07 · Bài tập — Deployment strategies

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Vẽ
Vẽ % traffic vào v2 theo thời gian cho bốn chiến lược; đánh dấu lúc phát hiện lỗi ở phút thứ 5 và số người bị ảnh hưởng.

### E2. Rolling
10 pod, `maxSurge: 2, maxUnavailable: 1`. Tối đa và tối thiểu bao nhiêu pod? Pod mới không bao giờ ready thì dừng ở trạng thái nào?

### E3. Tương thích
Thay đổi nào deploy một lần là an toàn: (a) thêm cột nullable; (b) đổi tên trường JSON trong Kafka; (c) thêm giá trị enum mới vào response; (d) xóa endpoint không ai gọi; (e) đổi định dạng giá trị cache.

### E4. Số mẫu
120 req/s, canary 5%, cần 1.500 request. Chờ bao lâu? Với 6 req/s thì sao?

## 🟡 L2 — Apply
### E5. Canary bằng tay
Làm [lab/](./lab/README.md).
- [ ] Bản lỗi bị dừng ở ≤ 10%; bảng lỗi theo phiên bản.

### E6. Kế hoạch canary
Viết kế hoạch một trang cho một service thật: bậc, thời gian, metric, ngưỡng, ai quyết định.
- [ ] Có số request tối thiểu mỗi bậc, tính từ traffic thật.

### E7. Blue-green
Trong lab, làm bản blue-green: chuyển, để green ghi dữ liệu, quay lại blue.
- [ ] Tạo được một trường hợp blue *không* đọc được dữ liệu của green.

## 🔴 L3 — Deep
### E8. Canary "đạt", production hỏng
```text
14:00 canary 5%: lỗi 0,0%, p99 38 ms (stable: 0,4%, 210 ms). Tự động thăng 25→50→100%
14:20 100%: lỗi 31%. Quay lại lúc 14:27
canary_requests_total trong 10 phút đầu: 412, trong đó 412 là GET /actuator/health
```
1. Vì sao mọi số đo đều đẹp? 2. Vì sao "p99 tốt hơn 5 lần" phải là tín hiệu báo động? 3. Traffic thật đã đi đâu? Hai giả thuyết. 4. Sửa điều kiện thăng cấp.
- [ ] Viết được điều kiện dạng PromQL hoặc giả mã.

## 🏆 Challenge
Shadow traffic: sao chép request đọc sang v2, so JSON hai bên, báo tỉ lệ khác nhau.

---
➡️ Đáp án: [solutions.md](./solutions.md)
