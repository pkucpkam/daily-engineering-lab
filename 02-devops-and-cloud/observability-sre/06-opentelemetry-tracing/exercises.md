# OBS-06 · Bài tập — Distributed tracing

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đọc header
`00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-00`. Trace id? Cha? Có được ghi không?

### E2. Đọc trace
Span cha 900 ms; con: SQL 5 ms × 60 lần nối tiếp; HTTP 100 ms; khoảng trống 480 ms trước span cuối. Ba quan sát, ba giả thuyết?

### E3. Đứt ở đâu?
Triệu chứng → nguyên nhân: (a) trace mới bắt đầu ngay sau NGINX; (b) span DB thành gốc riêng trong cùng service; (c) 30% trace thiếu service C, ngẫu nhiên; (d) consumer luôn có trace riêng.

### E4. Tên và thuộc tính
Sửa: `span "checkout user 991 cart 5"`; `span "SELECT * FROM t WHERE id=8812"`.

## 🟡 L2 — Apply
### E5. Ba service + Kafka
Làm [lab/](./lab/README.md).
- [ ] Ảnh một trace đủ 4 chặng, có span nghiệp vụ.

### E6. Tính lấy mẫu
1.500 rps, 25 span/trace, lỗi 0,2%, chậm (>1 giây) 0,5%. So: 100%; head 5%; tail (lỗi + chậm + 1%).
- [ ] Span/giây và trace lỗi/phút cho từng cách.

### E7. Outbox
Thêm `traceparent` vào bảng outbox và relay.
- [ ] Trace nối liền từ HTTP tới consumer.

## 🔴 L3 — Deep
### E8. Không có trace nào của sự cố
```text
Head sampling 1% ở gateway; internal services: sampler=always_on
Sự cố: 40 thanh toán lỗi trong 1 giờ. Tìm trace lỗi: 0 kết quả có gateway; 40 trace "cụt" bắt đầu từ payment
Kho trace: 310 GB/ngày, 96% là trace cụt
```
1. Giải thích cả hai hiện tượng. 2. Vì sao dung lượng lớn dù lấy mẫu 1%? 3. Cấu hình đúng, hai phương án. 4. Với 40 trace cụt, điều tra tiếp bằng gì?
- [ ] Nói rõ vai trò của cờ sampled trong `traceparent`.

## 🏆 Challenge
Bật exemplar: từ một đỉnh p99 trên Grafana bấm thẳng tới trace trong Tempo.

---
➡️ Đáp án: [solutions.md](./solutions.md)
