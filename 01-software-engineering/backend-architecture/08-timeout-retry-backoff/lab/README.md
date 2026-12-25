# ARCH-08 · Lab — Retry storm ba tầng

> **Mục tiêu:** đếm được mức khuếch đại tải, thấy sóng đồng bộ khi thiếu jitter, và thấy budget chặn nó.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Bạn tự gõ, chạy, và sửa lỗi nếu có. Chỉ cần JDK 21.

## 1. Khung mô phỏng
`RetryStorm.java`, chạy bằng `java RetryStorm.java`:

```java
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class RetryStorm {
    static final int BUCKETS = 100;                                   // mỗi ô 100 ms, tổng 10 giây
    static final AtomicIntegerArray arrivals = new AtomicIntegerArray(BUCKETS);
    static long startNanos;

    static long elapsedMillis() { return (System.nanoTime() - startNanos) / 1_000_000; }

    /** Tầng dưới cùng: chết trong giây thứ 2 tới thứ 3, còn lại phục vụ tốt. */
    static void database() throws Exception {
        long now = elapsedMillis();
        int bucket = (int) (now / 100);
        if (bucket < BUCKETS) arrivals.incrementAndGet(bucket);
        if (now >= 2000 && now < 3000) throw new TimeoutException("db stalled");
    }

    interface Call { void run() throws Exception; }
    interface Backoff { long delayMillis(int attempt); }

    static void withRetry(Call call, int maxAttempts, Backoff backoff) throws Exception {
        for (int attempt = 0; ; attempt++) {
            try { call.run(); return; }
            catch (Exception e) {
                if (attempt + 1 >= maxAttempts) throw e;
                Thread.sleep(backoff.delayMillis(attempt));
            }
        }
    }

    static void experiment(String name, int layers, Backoff backoff) throws Exception {
        for (int i = 0; i < BUCKETS; i++) arrivals.set(i, 0);
        startNanos = System.nanoTime();
        AtomicInteger failed = new AtomicInteger();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int tick = 0; tick < 700; tick++) {                  // 7 giây, 200 req/s
                for (int i = 0; i < 2; i++) pool.submit(() -> {
                    Call call = RetryStorm::database;
                    for (int l = 0; l < layers; l++) {                // bọc thêm từng tầng retry
                        Call inner = call;
                        call = () -> withRetry(inner, 3, backoff);
                    }
                    try { call.run(); } catch (Exception e) { failed.incrementAndGet(); }
                });
                Thread.sleep(10);
            }
        }
        int total = 0, peak = 0;
        System.out.println("\n== " + name);
        for (int i = 15; i < 60; i++) {
            int n = arrivals.get(i); peak = Math.max(peak, n);
            System.out.printf("%4.1fs %4d %s%n", i / 10.0, n, "#".repeat(Math.min(100, n / 5)));
        }
        for (int i = 0; i < BUCKETS; i++) total += arrivals.get(i);
        System.out.printf("tổng=%d đỉnh/100ms=%d người dùng thấy lỗi=%d%n", total, peak, failed.get());
    }

    public static void main(String[] args) throws Exception {
        experiment("1 tầng, chờ cố định 200 ms", 1, a -> 200);
        experiment("3 tầng, chờ cố định 200 ms", 3, a -> 200);
        experiment("3 tầng, full jitter", 3, a -> ThreadLocalRandom.current().nextLong((200L << a) + 1));
        // TODO: chỉ tầng cuối retry + RetryBudget của bạn (E6)
    }
}
```

## 2. Các bước
1. **Dự đoán:** bình thường mỗi ô 100 ms có 20 request. Trong giây chết (2,0–3,0 s), ô cao nhất của mỗi thí nghiệm là bao nhiêu? Khoảng nào có "bậc thang"?
2. Chạy, so dự đoán với đồ thị ký tự `#`.
3. Thêm `RetryBudget` ở một tầng duy nhất. Đỉnh giảm còn bao nhiêu? Số người dùng thấy lỗi tăng hay giảm? Đó là đánh đổi bạn chọn.
4. Biến DB thành *yếu* thay vì chết: cho phép tối đa 30 request mỗi 100 ms, vượt thì lỗi. Tải bình thường là 20. Sau khi sự cố qua, hệ thống có tự hồi không? So 3 tầng và 1 tầng + budget. Đây là metastable failure của E8.

## 3. Kết quả của bạn
| Thí nghiệm | Dự đoán đỉnh | Đỉnh đo được | Tổng lời gọi | Người dùng thấy lỗi |
| :--- | ---: | ---: | ---: | ---: |
| 1 tầng, cố định | | | | |
| 3 tầng, cố định | | | | |
| 3 tầng, full jitter | | | | |
| 1 tầng + budget | | | | |

**Kỳ vọng xu hướng:** 3 tầng tạo đỉnh cao gấp nhiều lần 1 tầng. Jitter làm đồ thị phẳng hơn nhưng *tổng* lời gọi gần như không đổi. Chỉ có bớt tầng và budget mới giảm tổng.

## 4. Kiểm tra timeout thật
Dùng JDK mở một cổng im lặng: `new ServerSocket(9999)` rồi `accept()` và không làm gì. Gọi bằng `HttpClient` khi không đặt timeout, khi có `connectTimeout`, và khi có `HttpRequest.timeout`. Trường hợp nào thoát ra được?

## 5. Khi gặp lỗi
- Thí nghiệm chạy lâu hơn 10 giây: backoff cộng dồn qua 3 tầng; ô ngoài phạm vi bị bỏ qua, đúng thiết kế.
- `Unhandled exception` khi biên dịch lambda: interface `Call` phải khai báo `throws Exception`.
- Đỉnh thấp hơn lý thuyết 9 hoặc 27 lần: phần lớn retry rơi ra *sau* giây chết. Kéo dài thời gian chết và quan sát.
