# CTR-10 · Bài tập — Requests, limits & QoS

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. QoS nào?
(a) request = limit cả hai; (b) chỉ memory request = limit; (c) không khai gì; (d) hai container, một có đủ, một không khai gì.

### E2. Có vừa không?
Node còn cấp phát được 3,6 core, 14 GB. Đã có 4 pod request 500m/2Gi, đang dùng thật 100m/1Gi. Thêm được mấy pod 500m/2Gi?

### E3. Tính hãm
Limit 1 CPU. 4 thread, mỗi thread cần 60 ms CPU, bắt đầu cùng lúc ở đầu khung. Khi nào xong? Với limit 2? Không limit, node 8 core rảnh?

### E4. Ai chết trước?
Node cạn bộ nhớ. A: request 1Gi, dùng 900Mi. B: request 500Mi, dùng 800Mi. C: không khai, dùng 200Mi.

## 🟡 L2 — Apply
### E5. Hãm JVM
Làm [lab/](./lab/README.md).
- [ ] Bảng p50/p99 và `nr_throttled` cho 4 cấu hình.

### E6. Chọn số
Cho một service thật hoặc lab: đo 15 phút dưới tải, đề xuất request/limit.
- [ ] Mỗi con số có số đo đi kèm.

### E7. Quota
Tạo namespace có quota, deploy vượt quota.
- [ ] Tìm ra thông báo lỗi ở đâu; giải thích vì sao `get pod` không hiện gì.

## 🔴 L3 — Deep
### E8. Bỏ CPU limit, sự cố khác xuất hiện
```text
Thứ hai: bỏ CPU limit của 30 service. p99 giảm 60%.
Thứ tư 14:00: job "report" (request 100m, không limit) dùng 28/32 core của node-4.
Trên node-4: orders (request 200m, dùng bình thường 1.400m) p99 80 → 1.900 ms. Node khác bình thường.
```
1. Vì sao orders chậm dù "K8s chia công bằng"? Tính phần CPU orders được đảm bảo. 2. Bỏ limit có sai không? 3. Hai cách sửa, cách nào là gốc? 4. Làm sao tìm các service có cùng rủi ro bằng một truy vấn?
- [ ] Có phép tính trọng số.

## 🏆 Challenge
Viết báo cáo: với mỗi deployment, tiền lãng phí = (request − p95 dùng) × giá CPU·giờ.

---
➡️ Đáp án: [solutions.md](./solutions.md)
