# ARCH-07 · Đáp án — Cache stampede, hot key, penetration, avalanche

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

1. `3.000 × 0,4 = 1.200` request miss. Pool cho tối đa `12 × 20 = 240` query cùng lúc; 960 request còn lại chờ connection và giữ thread. 240 query nặng cùng lúc thường làm mỗi câu chậm hơn 400 ms, nên con số thật còn cao hơn.
2. Tối đa **12**.
3. Cửa sổ ngắn 10 lần → 120 request. Đỡ nhiều nhưng chưa hết. Tối ưu query và single-flight bổ sung nhau.

**Sai phổ biến:** lấy 1.200 chia 12 rồi nói mỗi DB chịu 100. Chỉ có một DB, nó nhận tất cả.
</details>

### E2
<details><summary>Xem đáp án</summary>

1. **Avalanche** (nhiều key khác nhau, đúng giờ) → jitter TTL trong job nạp sẵn.
2. **Stampede** (cùng tham số) → single-flight.
3. **Penetration** (id tăng dần = có người quét) → validate, rate limit theo IP, cache rỗng/Bloom.
4. **Hot key** → cache cục bộ TTL ngắn. `SLOWLOG` trống loại trừ lệnh O(N): lệnh nhanh, chỉ là quá nhiều.
</details>

### E3
<details><summary>Xem đáp án</summary>

1. **Sai về lý thuyết, đúng trong vận hành.** Filter không báo thiếu với phần tử *đã thêm*. Nhưng sản phẩm mới tạo mà chưa thêm vào filter sẽ bị chặn.
2. **Sai.** Jitter rải nhiều key ra; một key vẫn hết hạn tại một thời điểm và mọi request vẫn cùng miss.
3. **Sai.** Xảy ra ít lần hơn 60 lần, nhưng mỗi lần vẫn nặng y như cũ, vì cỡ sự cố chỉ phụ thuộc QPS và thời gian nạp.
4. **Sai.** Khóa hết hạn giữa chừng → người thứ hai cũng nạp → 2 query, cả hai đều đọc dữ liệu thật. Có thể ghi đè một bản cũ hơn vài giây, và TTL giới hạn việc đó.
</details>

### E4
<details><summary>Xem đáp án</summary>

- 1%: `−ln(0,01)/0,4805 = 9,585` bit → 479 triệu bit ≈ **60 MB**, k ≈ 7. Lọt 100 req/s.
- 0,1%: `14,38` bit → 719 triệu bit ≈ **90 MB**, k ≈ 10. Lọt 10 req/s.

Thêm 50% bộ nhớ giảm tỉ lệ nhầm 10 lần. Cả hai đều vừa RAM của một instance.
</details>

### E5
<details><summary>Xem đáp án</summary>

Code ở README §4.2. Khung test:
```java
@Test
void fiftyCallersShareOneLoad() throws Exception {
    var flight = new SingleFlight<String, String>();
    var calls = new AtomicInteger();
    var start = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(50)) {
        var futures = IntStream.range(0, 50).mapToObj(i -> pool.submit(() -> {
            start.await();
            return flight.load("k", () -> { calls.incrementAndGet(); sleep(100); return "v"; });
        })).toList();
        start.countDown();
        for (var f : futures) assertThat(f.get()).isEqualTo("v");
    }
    assertThat(calls).hasValue(1);
}
```
Xóa `finally`: test "lần gọi sau chạy lại loader" đỏ, vì future cũ (kể cả future lỗi) nằm mãi trong map. Tệ hơn "không cache": đây là cache không bao giờ hết hạn mà không ai biết.

Test dựa vào loader ngủ 100 ms để mọi thread kịp tới. Muốn chắc chắn hơn: loader chờ một latch chỉ mở khi 49 người kia đã vào hàng.
</details>

### E6
<details><summary>Xem đáp án</summary>

- Còn hạn mềm → trả, không làm gì.
- Quá hạn mềm, còn hạn cứng → trả bản cũ ngay, `refreshExecutor.submit(() -> singleFlight.load(key, …))`. Single-flight bảo đảm 100 request chỉ sinh 1 lần nạp trên mỗi instance.
- Quá hạn cứng → phải chờ nạp, như cache thường.

Nạp nền thất bại liên tục: khách vẫn thấy bản cũ tới hết hạn cứng (5 lần hạn mềm), sau đó mới lỗi. Đó là *đặc tính tốt* (chịu được DB chết vài phút) và cũng là *nguy hiểm* (lỗi im lặng). Cần metric "tuổi của dữ liệu đang phục vụ" và số lần nạp nền thất bại.

**Sai phổ biến:** nạp nền bằng thread pool không giới hạn hàng đợi. DB chậm thì hàng đợi phình cho tới khi hết heap.
</details>

### E7
<details><summary>Xem đáp án</summary>

```java
BloomFilter(int n, double p) {
    m = (int) Math.ceil(-n * Math.log(p) / (Math.log(2) * Math.log(2)));
    k = Math.max(1, (int) Math.round((double) m / n * Math.log(2)));
    bits = new BitSet(m);
}
int index(long h1, long h2, int i) { return (int) Math.floorMod(h1 + i * h2, (long) m); }
```
Tỉ lệ nhầm lý thuyết: `(1 − e^(−k·n/m))^k`. Với `p = 1%`, thêm gấp đôi số phần tử: `k·n/m ≈ 1,46` → `(1 − 0,232)^7 ≈ 16%`. Vượt dung lượng thiết kế thì filter hỏng rất nhanh → phải theo dõi số phần tử đã thêm.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1. Hai sự cố.** *Stampede* trên trang chủ: chỉ một key nhưng chiếm 58% query, mỗi lần 650 ms. Nếu riêng trang chủ nhận 10.000 req/s thì một lần hết hạn sinh `10.000 × 0,65 = 6.500` request cùng miss. *Avalanche* trên danh mục: 4.100 key khác nhau biến mất cùng lúc do bị xóa. Không phải eviction (`evicted_keys` không đổi), không phải Redis quá tải (CPU 35%).

**2. Không tự hồi:** pool đầy → câu dựng trang chủ chờ lâu → timeout trước khi kịp ghi cache → key vẫn trống → request mới lại miss. Client retry thêm 17% tải. Đây là *metastable failure*: nguyên nhân ban đầu (xóa key) đã qua, nhưng vòng lặp tự nuôi nó.

**3. Mười phút:**
1. Giảm tải trang chủ ngay: phục vụ bản tĩnh từ CDN, hoặc bật cờ trả bản cũ. Bỏ được 58% query.
2. Một người chạy tay câu dựng trang chủ, ghi vào Redis với TTL dài.
3. Giới hạn số request được xuống DB cho danh mục, phần dư trả 503 kèm `Retry-After`; nới dần khi hit-rate lên.

Không thêm connection: 240 query nặng đã quá sức DB, thêm chỉ chậm hơn. Không restart app: cache cục bộ cũng mất.

**4. Nút "Publish":** không xóa mà **dựng bản mới rồi thay**: job tính nội dung mới, ghi đè key, theo lô, có jitter. Trang chủ dùng hạn mềm + single-flight. Khóa nút này trong 30 phút trước giờ mở bán, hoặc bắt chạy thử trước.

**Sai phổ biến:** "lần sau đừng bấm nút". Người ta sẽ bấm; hệ thống phải chịu được.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. 1.000 request cùng miss trong 200 ms, cùng chạy một query; query chậm đi làm cửa sổ dài ra, sinh thêm miss, vòng lặp tự nuôi.
2. Single-flight gộp request *cùng key*. Avalanche là nhiều key, mỗi key một lần nạp, không có gì để gộp.
3. Thêm phần tử thì bật k bit. Gặp bit 0 → chắc chắn chưa thêm. Toàn bit 1 → có thể do phần tử khác bật.
4. Hạn mềm quyết định *khi nào làm mới*, TTL quyết định *khi nào không còn được dùng*. Được: không ai chờ, chịu được DB chết ngắn. Mất: dữ liệu cũ lâu hơn.
5. Một key luôn nằm trên một node. Cache trong tiến trình vài giây, hoặc nhân bản thành nhiều key.
</details>
