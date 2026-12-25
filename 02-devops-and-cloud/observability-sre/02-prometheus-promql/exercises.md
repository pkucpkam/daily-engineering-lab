# OBS-02 · Bài tập — Prometheus & PromQL

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Tính tay
Scrape 15 giây, mẫu: 1000, 1060, 1120, 30, 90. `increase` (bỏ qua ngoại suy) và `rate` trên cửa sổ 60 giây?

### E2. Chọn loại
Số đơn đã tạo; số thread đang bận; thời gian xử lý; nhiệt độ; số byte đã gửi; độ dài hàng đợi.

### E3. Đọc thùng
```text
le=0.1: 900   le=0.3: 970   le=1: 995   le=+Inf: 1000
```
Bao nhiêu % dưới 300 ms? p99 nằm trong thùng nào? Nội suy ra khoảng bao nhiêu?

### E4. Sửa
`avg(rate(errors_total[5m])) / avg(rate(requests_total[5m]))` theo pod; `rate(queue_size[5m])`; `histogram_quantile(0.95, sum(rate(x_bucket[5m])))`.

## 🟡 L2 — Apply
### E5. Mười câu
Làm [lab/](./lab/README.md).
- [ ] Mỗi câu có câu hỏi tiếng Việt và ảnh kết quả.

### E6. Metric nghiệp vụ
Thêm 3 metric nghiệp vụ cho một service.
- [ ] Nhãn đều là tập đóng; counter khởi tạo về 0.

### E7. Recording rule
Viết rule cho rps, tỉ lệ lỗi, p99 theo `application`.
- [ ] `promtool check rules` và một unit test `promtool test rules`.

## 🔴 L3 — Deep
### E8. Đỉnh 40.000 rps ma
```text
Biểu đồ rps bình thường 800, thỉnh thoảng vọt 40.000 trong một phút, đúng lúc deploy
Truy vấn (recording rule):  total:requests = sum(http_requests_total)
Dashboard:                  rate(total:requests[1m])
HPA dùng cùng truy vấn → mỗi lần deploy scale lên max
```
1. Dựng lại con số: 10 pod, mỗi counter 250.000, một pod restart. 2. Vì sao chỉ khi deploy? 3. Sửa rule và dashboard. 4. Dữ liệu lịch sử của rule cũ còn dùng được không?
- [ ] Phép tính ra được bậc độ lớn 40.000.

## 🏆 Challenge
Bật native histogram; so số chuỗi và sai số p99 với histogram thường.

---
➡️ Đáp án: [solutions.md](./solutions.md)
