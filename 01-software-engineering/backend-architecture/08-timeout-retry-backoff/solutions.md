# ARCH-08 · Đáp án — Timeout, Retry, Backoff & Jitter

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

1. 2 giây (connect timeout). 2. Gần như ngay lập tức. 3. 5 giây (read timeout). 4. **600 giây**: 200 lần × 3 giây, mỗi khoảng im lặng 3 giây < 5 giây nên không bao giờ bị ngắt. 5. Vô hạn về lý thuyết; thực tế chờ tới khi có connection trả lại, tức có thể 10 phút.

**Bài học:** tình huống 4 và 5 là lý do phải có timeout tổng *và* acquire timeout.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Có, sau 10 giây (cộng jitter). (b) **Không**: có thể đã trừ tiền; phải tra trạng thái hoặc dùng idempotency key. (c) Có: chưa tới server. (d) Có: PUT idempotent. (e) Có: key bảo vệ. (f) Không. (g) Không retry y nguyên; làm mới token rồi thử **một** lần.
</details>

### E3
<details><summary>Xem đáp án</summary>

1. `2 × 3 × 3 × 4 = 72`. 2. `500 × 72 = 36.000 query/s` về lý thuyết (thực tế bị chặn bởi thread và pool, nhưng chính việc chạm các giới hạn đó là sự cố). 3. `500 × 1,1 = 550`, cộng phần người dùng tự bấm lại.
</details>

### E4
<details><summary>Xem đáp án</summary>

Một phương án: timeout tổng mỗi lần **800 ms** (trên p99,9), tối đa **2** lần gọi, backoff full jitter trần 200 ms. Tệ nhất: `800 + 200 + 800 = 1.800 ms < 2.000`.

Khi đối tác treo: mỗi request giữ thread tới 1,8 giây → `100 × 1,8 = 180` thread > 80. **Không ổn.** Phải thêm giới hạn: bulkhead 80 và từ chối ngay phần dư, hoặc circuit breaker, hoặc bỏ retry khi lỗi là timeout: `100 × 0,8 = 80`, vừa sát mép, vẫn cần breaker.

**Sai phổ biến:** chỉ kiểm tra độ trễ mà quên kiểm tra số thread. Cấu hình đẹp lúc bình thường, chết lúc sự cố.
</details>

### E5
<details><summary>Xem đáp án</summary>

Khung ở README §4.2. Các điểm hay sai:
- `BASE << attempt` tràn số khi attempt lớn → giới hạn attempt hoặc dùng `Math.min` trước.
- Bắt `InterruptedException` rồi retry tiếp: sai. Phải `Thread.currentThread().interrupt()` và dừng, vì có người đang yêu cầu tắt.
- Test bằng `Sleeper` giả ghi lại các khoảng chờ: `assertThat(delays).allSatisfy(d -> assertThat(d).isBetween(0L, cap))`.
- Test tính ngẫu nhiên: đừng assert giá trị cụ thể, assert khoảng.
</details>

### E6
<details><summary>Xem đáp án</summary>

```java
final class RetryBudget {
    private static final long UNIT = 1000;
    private final AtomicLong tokens;
    private final long max, perRequest;

    RetryBudget(double ratio, int maxTokens) {
        max = maxTokens * UNIT;
        perRequest = Math.round(ratio * UNIT);
        tokens = new AtomicLong(max);
    }
    void onRequest() { tokens.updateAndGet(t -> Math.min(max, t + perRequest)); }
    boolean tryRetry() {
        long before = tokens.getAndUpdate(t -> t >= UNIT ? t - UNIT : t);
        return before >= UNIT;
    }
}
```
Vì sao có trần: không có trần thì một đêm yên tĩnh tích hàng triệu token, và sự cố buổi sáng được retry thả cửa.

README §4.2 nạp token khi *thành công*, ở đây nạp theo *request gốc*. Cả hai đều dùng được; nạp khi thành công thì cạn nhanh hơn lúc sự cố.
</details>

### E7
<details><summary>Xem đáp án</summary>

1. Gateway chờ 3s nhưng order có thể mất `3 × (5+10) + 2 = 47s` → làm việc cho người đã đi.
2. Gateway retry `POST /orders` không idempotency key → đơn trùng.
3. Gọi shipping trong transaction: giữ connection DB tới 47s → pool cạn.
4. Hai tầng cùng retry: `3 × 3 = 9`.
5. Wait cố định 1s, không jitter.
6. Listener retry vô hạn không backoff: một message lỗi chặn cả partition, nã liên tục vào order ([PAT-17](../../patterns/dead-letter-queue.md)).
7. Connect 5s quá dài trong mạng nội bộ; không có timeout tổng.

| Chỗ | Sửa | Lý do |
| :--- | :--- | :--- |
| gateway | timeout 3s, retry 0 cho POST | không biết idempotent |
| shipping client | connect 300 ms, tổng 800 ms, 2 lần, full jitter 200 ms → tệ nhất 1,8s | vừa trong 3s |
| order-service | lưu đơn `PENDING` → commit → gọi shipping bất đồng bộ (outbox) | không giữ connection, không mất đơn |
| listener | backoff mũ + jitter, tối đa N lần, rồi DLQ | một message không chặn tất cả |
</details>

### E8
<details><summary>Xem đáp án</summary>

1. **Metastable failure.** DB khựng 20s làm hàng đợi dài ra. Request trong hàng đợi đều đã quá 2s, client bỏ đi và gửi bản mới. Inventory dùng toàn bộ CPU phục vụ những request *không ai còn chờ*, nên request mới cũng quá hạn. Nguyên nhân đầu đã hết, vòng lặp tự nuôi.
2. Tối đa `400 × 3 × 3 = 3.600`; đo được 3.400 vì một ít request thành công sớm. Không phải người dùng tăng.
3. 70% công sức là vô ích. Request cũ nhất 48s trong khi client chỉ chờ 2s: xử lý theo FIFO nghĩa là luôn làm việc đã quá hạn.
4. Ngay lập tức: (a) tắt retry ở order-service (cờ cấu hình) → tải về khoảng 1.200; (b) xóa hàng đợi của inventory: restart lần lượt hoặc giảm giới hạn kết nối để từ chối sớm; (c) nếu chưa đủ, chặn bớt tải ở gateway, nới dần. Thêm instance giúp được nhưng chậm, và có thể dồn thêm tải lên DB.
5. *Client:* một tầng retry, full jitter, budget, circuit breaker. *Server:* hàng đợi **ngắn và có giới hạn** (đầy thì trả 503 ngay), bỏ request đã quá deadline trước khi xử lý, giới hạn số request đồng thời.

**Sai phổ biến:** "tăng timeout từ 2s lên 10s". Hàng đợi vẫn 48s nên vẫn vô ích, lại còn giữ thread phía client lâu gấp 5.
</details>

### Challenge
<details><summary>Gợi ý</summary>

Thời điểm tuyệt đối phụ thuộc đồng hồ hai máy khớp nhau; lệch 2 giây là sai hoàn toàn ([DIST-07](../../distributed-systems/07-time-clocks-ordering/README.md)). Thời gian còn lại chỉ sai bởi độ trễ mạng.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Lấy connection, connect, (TLS), read, tổng. Read timeout chỉ đo khoảng im lặng giữa hai lần nhận.
2. Sự cố đồng bộ các client; backoff giữ nguyên sự đồng bộ nên chúng quay lại cùng lúc.
3. 3⁴ = 81. Chỉ retry ở một tầng, thêm budget.
4. Connection refused/connect timeout: chắc chắn chưa tới server. Read timeout, reset, 502/504: không biết đã thực hiện chưa.
5. Số lần tối đa giới hạn từng request; budget giới hạn tổng retry của cả client, tự tắt khi lỗi hàng loạt.
</details>
