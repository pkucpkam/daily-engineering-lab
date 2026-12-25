# CTR-17 · Bài tập — Autoscaling

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Tính
5 pod, request 500m, dùng trung bình 400m, mục tiêu 60%. Mấy bản? Thêm metric rps: đo 45, mục tiêu 60. Cuối cùng mấy bản?

### E2. Tín hiệu
Chọn metric cho: API gọi DB; dịch vụ nén ảnh; consumer Kafka; WebSocket gateway.

### E3. Đọc trạng thái
```text
NAME    TARGETS          MINPODS MAXPODS REPLICAS
orders  <unknown>/60%    3       15      3
```
Ba nguyên nhân có thể? Nguy hiểm gì?

### E4. Ngưỡng lag
12 partition; mỗi pod 150 msg/s; vào 900 msg/s; chấp nhận trễ 1 phút. Số pod tối thiểu để theo kịp? `lagThreshold`?

## 🟡 L2 — Apply
### E5. CPU và rps
Làm [lab/](./lab/README.md).
- [ ] Hai biểu đồ cùng kịch bản tải; kết luận bằng số.

### E6. Ngân sách thời gian
Đo từng chặng §3.4 cho app của bạn.
- [ ] Bảng chặng, và một chặng đã rút ngắn được.

### E7. Chống dao động
Tạo tải răng cưa 2 phút lên, 2 phút xuống.
- [ ] Số lần đổi bản trước và sau khi chỉnh `behavior`.

## 🔴 L3 — Deep
### E8. Càng mở rộng càng chậm
```text
12:00 rps 300 → 420. DB có một truy vấn mất index từ lần deploy sáng nay: 8 ms → 90 ms
12:02 concurrency/pod vượt mục tiêu → 6 → 12 bản · 12:04 12 → 24 → 30 (max)
12:05 DB: 300 kết nối, CPU 100%, p99 14 s · pod liveness trượt, restart
Ops nâng maxReplicas lên 60
```
1. Vòng phản hồi nào xảy ra? 2. Vì sao concurrency tăng dù rps chỉ tăng 40%? Dùng định luật Little. 3. Nâng lên 60 sẽ làm gì? Hành động đúng trong 5 phút? 4. Ba rào chắn để lần sau HPA không khuếch đại sự cố.
- [ ] Có phép tính concurrency trước và sau.

## 🏆 Challenge
KEDA với hai trigger: cron (nâng sàn trước giờ cao điểm) và lag.

---
➡️ Đáp án: [solutions.md](./solutions.md)
