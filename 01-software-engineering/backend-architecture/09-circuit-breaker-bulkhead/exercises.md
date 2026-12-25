# ARCH-09 · Bài tập — Circuit Breaker, Bulkhead, Rate limiter

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Theo dõi trạng thái
Cửa sổ 10 lời gọi cuối, tối thiểu 5 mẫu, ngưỡng 50%, half-open cho 2 lời gọi. Chuỗi kết quả (✓ thành công, ✗ lỗi): `✓ ✗ ✗ ✓ ✗ | ? ? | (hết thời gian chờ) ✓ ✗ | ?`. Ghi trạng thái sau mỗi lời gọi; dấu `?` nào được gọi thật?

### E2. Thuốc nào cho bệnh nào?
Chọn timeout / bulkhead / breaker / rate limiter / không gì cả: (a) đối tác cho phép 50 req/s, vượt bị phạt; (b) service gợi ý thỉnh thoảng chậm 10 giây; (c) đối tác chết hẳn 30 phút, mỗi lời gọi chờ hết 2 giây timeout; (d) báo cáo của kế toán làm chậm màn hình bán hàng; (e) DB chính của app chết.

### E3. Tính cỡ
App 200 thread, 600 req/s. Mỗi request gọi: A (bắt buộc, p99 80 ms), B (tùy chọn, p99 150 ms), C (tùy chọn, p99 40 ms). Tính bulkhead cho B và C (biên 30%). Nếu B và C cùng treo với timeout 1 giây, còn bao nhiêu thread cho A? Có đủ không?

### E4. Fallback hợp lệ?
Đánh giá từng fallback: (a) hệ tính phí ship chết → miễn phí ship; (b) số dư ví không lấy được → hiện 0đ; (c) dịch vụ chống gian lận chết → cho qua mọi đơn; (d) đánh giá sản phẩm không tải được → ẩn khối; (e) tỉ giá không lấy được → dùng tỉ giá 5 phút trước.

## 🟡 L2 — Apply
### E5. Tự viết circuit breaker tối thiểu
Cửa sổ theo số lượng, ba trạng thái, `Clock` tiêm vào. **Từng bước:** (1) viết bảng chuyển trạng thái; (2) mỗi mũi tên một test với `Clock` giả; (3) viết code; (4) nghĩ về đồng thời: hai thread cùng thấy "hết thời gian chờ" thì sao?
- [ ] Mỗi mũi tên trong sơ đồ §2 có một test.
- [ ] Lời gọi vượt số cho phép ở half-open bị từ chối.
- [ ] Kết quả của lời gọi bắt đầu lúc CLOSED nhưng kết thúc lúc HALF_OPEN không được tính nhầm.

### E6. Bulkhead bằng Semaphore cho hệ Java 7
Viết `Bulkhead` với `Semaphore`, `call(Callable)`, ném `BulkheadFullException` khi đầy.
- [ ] Permit luôn được trả lại kể cả khi lỗi; **không** trả permit khi chưa lấy được.
- [ ] Test: 10 lời gọi treo, lời gọi 11 bị từ chối trong < 10 ms.

### E7. Sửa cấu hình flapping
```yaml
slidingWindowType: COUNT_BASED
slidingWindowSize: 5
failureRateThreshold: 20
waitDurationInOpenState: 1s
permittedNumberOfCallsInHalfOpenState: 1
```
Dependency có nền lỗi 2%, 300 req/s, mất khoảng 40 giây để khởi động lại. Giải thích từng dòng sai ở đâu, tính xác suất mở nhầm của một cửa sổ, đề xuất giá trị mới.
- [ ] Có phép tính xác suất.

## 🔴 L3 — Deep
### E8. Breaker có mà vẫn sập
```text
10:00 partner-tax tăng độ trễ từ 80 ms lên 29 s (không lỗi)
10:01 order-api: 200/200 thread bận, /health timeout → load balancer loại dần instance
Metric breaker partner-tax: CLOSED suốt sự cố, failureRate = 0%
Cấu hình: failureRateThreshold=50, slidingWindow=100 COUNT, HTTP read timeout=30s, không bulkhead
Tải: 50 req/s cần thuế
Thread dump: 200 thread ở SocketInputStream.read ← TaxClient.calculate
```
1. Vì sao breaker đứng yên? Có ≥ 2 lý do. 2. Mất bao lâu để cạn thread? 3. Vì sao load balancer làm tình hình tệ hơn? 4. Thiết kế lại: timeout, bulkhead, breaker, fallback nghiệp vụ cho *tính thuế*. 5. Viết test tự động để sự cố này không quay lại.
- [ ] Fallback được lập luận bằng nghiệp vụ, gồm phương án "không fallback".

## 🏆 Challenge
Thêm bulkhead + breaker cho một lời gọi ngoài của Project 1; dùng Toxiproxy thêm 5 giây trễ và chứng minh p99 các API khác không đổi.

---
➡️ Đáp án: [solutions.md](./solutions.md)
