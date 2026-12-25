# ARCH-09 · Lab — Dependency chậm: có và không có vách ngăn

> **Mục tiêu:** thấy một dependency tùy chọn chậm lại giết cả API, rồi thấy bulkhead và breaker cứu nó.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Chỉ cần JDK 21, không cần thư viện. Bạn tự gõ, chạy và sửa.

## 1. Khung
`Cascade.java`, chạy `java Cascade.java`:

```java
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class Cascade {
    static volatile long recommendDelay = 20;                       // ms, đổi giữa chừng để gây sự cố
    static final ExecutorService serverThreads = Executors.newFixedThreadPool(50);   // "Tomcat" 50 thread

    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { throw new RuntimeException(e); } }
    static String price()     { sleep(5);  return "100k"; }
    static String recommend() { sleep(recommendDelay); return "items"; }

    interface Guard { String call(Callable<String> action, String fallback); }

    static final Guard NONE = (action, fallback) -> {
        try { return action.call(); } catch (Exception e) { return fallback; }
    };

    static Guard bulkhead(int max) {
        Semaphore s = new Semaphore(max);
        return (action, fallback) -> {
            if (!s.tryAcquire()) return fallback;
            try { return action.call(); } catch (Exception e) { return fallback; } finally { s.release(); }
        };
    }
    // TODO: static Guard breaker(Guard inner) { ... }  dùng breaker của E5

    static void run(String name, Guard guard) throws Exception {
        recommendDelay = 20;
        AtomicInteger ok = new AtomicInteger(), slow = new AtomicInteger(), fallback = new AtomicInteger();
        for (int second = 0; second < 6; second++) {
            if (second == 2) recommendDelay = 3000;                  // sự cố bắt đầu
            for (int i = 0; i < 100; i++) {                         // 1.000 req/s
                for (int j = 0; j < 10; j++) {
                    long arrived = System.nanoTime();
                    serverThreads.submit(() -> {
                        price();
                        if (guard.call(Cascade::recommend, "FALLBACK").equals("FALLBACK")) fallback.incrementAndGet();
                        long ms = (System.nanoTime() - arrived) / 1_000_000;  // tính cả thời gian xếp hàng
                        (ms < 200 ? ok : slow).incrementAndGet();
                    });
                }
                Thread.sleep(10);
            }
            System.out.printf("%-10s giây %d: nhanh=%4d chậm=%4d fallback=%4d hàng đợi=%d%n", name, second,
                    ok.getAndSet(0), slow.getAndSet(0), fallback.getAndSet(0),
                    ((ThreadPoolExecutor) serverThreads).getQueue().size());
        }
        ((ThreadPoolExecutor) serverThreads).getQueue().clear();
        Thread.sleep(3500);
    }

    public static void main(String[] args) throws Exception {
        run("none", NONE);
        run("bulkhead", bulkhead(30));
        serverThreads.shutdownNow();
    }
}
```

## 2. Các bước
1. **Tính trước:** bình thường cần bao nhiêu thread (`1.000 × 25 ms`)? Sau giây thứ 2, bản `none` cạn 50 thread trong bao lâu?
2. **Dự đoán** cột "nhanh" ở giây 3–5 cho cả hai bản, rồi chạy.
3. Đổi bulkhead thành 5 và thành 50. Giải thích hai kiểu hỏng khác nhau.
4. Thêm breaker từ E5 bọc ngoài bulkhead: số lời gọi *thật sự* tới `recommend()` trong sự cố giảm thế nào?
5. Đặt `recommendDelay` về 20 ở giây 4: breaker mất bao lâu để đóng lại?

## 3. Kết quả của bạn
| Bản | Nhanh (giây 1) | Nhanh (giây 4) | Hàng đợi cuối | Fallback (giây 4) |
| :--- | ---: | ---: | ---: | ---: |
| none | | | | |
| bulkhead 30 | | | | |
| bulkhead 5 | | | | |
| bulkhead 50 | | | | |
| breaker + bulkhead 30 | | | | |

**Kỳ vọng:** `none` gần như không còn request nhanh sau sự cố, hàng đợi tăng không ngừng. Bulkhead 30 giữ được phần lớn request nhanh, với fallback. Bulkhead 5 từ chối cả lúc bình thường. Bulkhead 50 bằng số thread nên vô dụng.

## 4. Tùy chọn: Resilience4j
Tạo dự án Spring Boot 3 với `resilience4j-spring-boot3`, `spring-boot-starter-aop`, `spring-boot-starter-actuator`, dùng cấu hình ở README §4.2, xem trạng thái ở `/actuator/circuitbreakers`. Thiếu starter AOP thì annotation **im lặng không có tác dụng**: một lỗi rất đáng tự gặp một lần.

## 5. Khi gặp lỗi
- Máy yếu, giây 0–1 đã có request chậm: giảm vòng `j` xuống 5 và tính lại.
- Chương trình không thoát: pool còn thread đang ngủ; kiểm tra `shutdownNow`.
