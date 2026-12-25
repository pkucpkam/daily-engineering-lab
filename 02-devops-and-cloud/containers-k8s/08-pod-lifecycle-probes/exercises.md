# CTR-08 · Bài tập — Pod lifecycle & probes

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Probe nào?
(a) cache đang nạp 40 giây sau khi khởi động; (b) deadlock hai thread; (c) hàng đợi nội bộ đầy tạm thời; (d) Redis chết.

### E2. Tính giờ
`periodSeconds: 10, timeoutSeconds: 2, failureThreshold: 3`. App treo lúc t=0. Bị giết sớm nhất và muộn nhất khi nào?

### E3. Vì sao chết lặp?
App khởi động 50 giây. `livenessProbe: initialDelaySeconds: 20, periodSeconds: 10, failureThreshold: 3`, không startup probe. Tính. Sửa bằng hai cách, cách nào tốt hơn?

### E4. Dòng thời gian tắt
`terminationGracePeriodSeconds: 30`, preStop ngủ 10, request dài nhất 25 giây. Chuyện gì xảy ra với request đó? Sửa số nào?

## 🟡 L2 — Apply
### E5. Rollout dưới tải
Làm [lab/](./lab/README.md).
- [ ] Bảng số lỗi của 4 cấu hình; cấu hình cuối 0 lỗi trên ≥ 3 lần chạy.

### E6. Dây chuyền
Trong lab, làm phụ thuộc chậm 30 giây với liveness "sai".
- [ ] Số restart; thời gian phục hồi so với liveness đúng.

### E7. Rà soát
Rà probe của mọi Deployment bạn có (hoặc một chart công khai phổ biến).
- [ ] Bảng: đường dẫn, kiểm gì, thời gian tới lúc giết, có rủi ro không.

## 🔴 L3 — Deep
### E8. Restart theo giờ cao điểm
```text
11:58 traffic 900 → 2.100 req/s · 12:01 pod-3 "Liveness probe failed: context deadline exceeded" → restart
12:02 pod-7, pod-1 · 12:04 cả 8 pod đã restart ít nhất một lần, CPU mỗi pod 100% của limit 500m
liveness: GET /health timeout 1s period 5s failure 3   ·  JVM khởi động 45s, lúc khởi động dùng 100% CPU
Hôm sau đội tăng failureThreshold lên 10: hết restart, p99 = 9 giây
```
1. Giải thích domino từ 11:58 tới 12:04. 2. Vì sao restart làm tệ thêm hai lần? 3. Tăng ngưỡng đã sửa gì, chưa sửa gì? 4. Ba thay đổi còn lại, theo thứ tự.
- [ ] Phân biệt triệu chứng (restart) và nguyên nhân (thiếu sức chứa).

## 🏆 Challenge
Viết bộ kiểm tra manifest: đọc YAML, cảnh báo khi liveness trùng readiness, thiếu startup, preStop + shutdown > grace period.

---
➡️ Đáp án: [solutions.md](./solutions.md)
