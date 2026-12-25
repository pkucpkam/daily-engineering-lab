# ARCH-09 · Đáp án — Circuit Breaker, Bulkhead, Rate limiter

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Bốn lời gọi đầu: CLOSED (mới 4 mẫu, chưa được kết luận dù lỗi 50%). Lời gọi 5 lỗi: 3/5 = 60% ≥ 50% → **OPEN**. Hai `?` đầu: từ chối, không gọi thật. Hết chờ → HALF_OPEN: ✓ rồi ✗ → 1/2 = 50% ≥ ngưỡng → **OPEN** lại. `?` cuối: từ chối.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Rate limiter. (b) Bulkhead + timeout; breaker theo lời gọi chậm nếu xảy ra thường xuyên. (c) Breaker: tiết kiệm 2 giây chờ vô ích cho mỗi khách. (d) Bulkhead: pool connection riêng cho báo cáo. (e) Không cần breaker: không có fallback có nghĩa; pool giới hạn và fail fast là đủ.
</details>

### E3
<details><summary>Xem đáp án</summary>

B: `600 × 0,15 = 90` → ×1,3 ≈ **117**. C: `600 × 0,04 = 24` → ≈ **32**. Khi cả hai treo: giữ tối đa 149 thread, còn 51. A cần `600 × 0,08 = 48`. **Sát mép**, không có biên cho phần xử lý khác.

Cách xử lý: tăng thread, chấp nhận B nhỏ hơn (90, từ chối một ít lúc cao điểm), giảm timeout, thêm breaker để ngắt sau vài giây, hoặc chuyển B, C sang gọi song song/bất đồng bộ. Ngoài ra, nếu các lời gọi tuần tự thì request nào kẹt ở B chưa gọi tới C, nên con số trên là trường hợp xấu nhất.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) Có thể, nếu *bộ phận kinh doanh đồng ý* và có trần chi phí; hiện "phí ship xác nhận sau" an toàn hơn. (b) **Nguy hiểm:** khách hoảng, số liệu sai; hiện "tạm thời chưa xem được". (c) **Nguy hiểm:** kẻ gian chỉ cần làm chết dịch vụ đó; nên giữ đơn chờ duyệt, hoặc cho qua đơn nhỏ của khách cũ. (d) Tốt. (e) Tốt nếu ghi rõ thời điểm và có giới hạn tuổi.

Quy luật: fallback tốt khiến người dùng biết *ít hơn*; fallback xấu khiến họ biết *sai*.
</details>

### E5
<details><summary>Xem đáp án</summary>

Điểm mấu chốt về đồng thời:
- Chuyển trạng thái bằng `AtomicReference<State>.compareAndSet(open, new HalfOpen(...))`: hai thread cùng thấy hết giờ, chỉ một thread đổi thành công, thread kia dùng trạng thái mới.
- Mỗi trạng thái là một object *bất biến về danh tính* giữ bộ đếm riêng. Lời gọi ghi nhận kết quả vào **chính object mà nó xin phép**, nên kết quả muộn của CLOSED cũ rơi vào object đã bỏ, không làm bẩn HALF_OPEN.
- Half-open: `AtomicInteger permits`, giảm bằng CAS, hết thì từ chối. Lời gọi thử không bao giờ trả kết quả (treo) sẽ giữ permit mãi → lại thấy vì sao phải có timeout.
</details>

### E6
<details><summary>Xem đáp án</summary>

```java
public <T> T call(Callable<T> action) throws Exception {
    if (!semaphore.tryAcquire()) {           // ngoài try: chưa lấy thì không được trả
        throw new BulkheadFullException(name);
    }
    try {
        return action.call();
    } finally {
        semaphore.release();
    }
}
```
Đặt `tryAcquire` *bên trong* `try` là lỗi kinh điển: bị từ chối mà vẫn `release()`, mỗi lần từ chối lại tăng giới hạn, bulkhead tự tan biến đúng lúc cần.
</details>

### E7
<details><summary>Xem đáp án</summary>

Cửa sổ 5, ngưỡng 20% → **một** lỗi là mở. Xác suất: `1 − 0,98⁵ ≈ 9,6%` mỗi cửa sổ; ở 300 req/s nghĩa là mở nhầm gần như liên tục. Chờ 1 giây trong khi cần 40 giây khởi động: khoảng 40 lần quấy. Một lời gọi thử: may mắn thành công → 300 req/s ập vào service vừa khởi động.

Đề xuất: `TIME_BASED` 10 giây, `minimumNumberOfCalls` 50 (khoảng 0,2 giây lưu lượng), ngưỡng 50%, thêm ngưỡng lời gọi chậm, chờ 20–30 giây, half-open 20 lời gọi. Khi đóng lại, nếu service cần làm nóng thì tăng tải dần ở load balancer (slow start).
</details>

### E8
<details><summary>Xem đáp án</summary>

1. (a) Không có lỗi nào: 29 giây < read timeout 30 giây nên mọi lời gọi đều *thành công*; không cấu hình ngưỡng lời gọi chậm. (b) Cửa sổ cần kết quả *hoàn thành*; trong 29 giây đầu chưa lời gọi nào xong, breaker không có dữ liệu mới. Cho dù 30 giây thành timeout thì breaker cũng chỉ mở sau nửa phút, khi thread đã cạn.
2. `200 / 50 = 4 giây`.
3. `/health` dùng chung thread pool nên timeout; LB loại instance, dồn tải sang instance còn lại, chúng cạn nhanh hơn. Health check cho LB nên phản ánh "instance này có hỏng *riêng* không", không phải tình trạng của dependency chung.
4. Timeout tổng 500 ms (p99 80 ms, còn rất rộng); bulkhead `50 × 0,08 = 4` → đặt 15; breaker lời gọi chậm > 300 ms, ngưỡng 50%, tối thiểu 20 mẫu. **Fallback:** thuế không được đoán bừa. Phương án: (i) tính bằng bảng thuế suất nội bộ cập nhật hằng ngày, đánh dấu "cần đối soát"; (ii) nhận đơn trạng thái chờ tính thuế; (iii) báo khách thử lại. Chọn (i) nếu kế toán chấp nhận sai số có đối soát, nếu không thì (ii).
5. Test: stub trả lời sau 5 giây, gửi 50 request song song cần thuế, đồng thời gọi API không cần thuế; assert API kia p99 < 200 ms và số thread kẹt ≤ 15.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Chết thì lỗi trả về ngay, thread được giải phóng. Chậm thì giữ thread, connection của mọi tính năng.
2. Xem sơ đồ §2. Half-open thử bằng một ít lời gọi, không đánh cược toàn bộ tải.
3. Mẫu nhỏ, ngưỡng sát nền, half-open một lời gọi, chờ quá ngắn.
4. `800 × 0,12 = 96`, thêm biên → khoảng 125. Bulkhead là giới hạn cứng, không cần gom mẫu.
5. Tốt: ẩn khối gợi ý. Nguy hiểm: số dư 0đ. Một bên thiếu thông tin, một bên sai thông tin.
</details>
