# ARCH-07 · Lab — Tạo ra stampede rồi dập nó

> **Mục tiêu:** đếm được số lần nạp trùng khi key hết hạn, trước và sau khi có single-flight; thấy jitter rải tải ra sao.
> **Thời lượng:** 60–90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Code dưới đây để bạn tự gõ và chạy; gặp lỗi thì tự gỡ theo mục 5.

## 0. Môi trường
JDK 21. Phần 1 và 2 chỉ cần một file Java, không cần Maven hay Docker. Phần 3 (tùy chọn) dùng lab của [ARCH-06](../../06-redis-caching-strategies/lab/README.md) và k6.

## 1. Stampede trong một file
Tạo `Stampede.java`, chạy bằng `java Stampede.java`:

```java
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;

public class Stampede {
    record Entry(String value, long expiresAt) {}

    static final Map<String, Entry> cache = new ConcurrentHashMap<>();
    static final AtomicInteger loads = new AtomicInteger();
    static final Semaphore dbCapacity = new Semaphore(20);      // DB chỉ chạy nổi 20 query một lúc

    static String loadFromDb() {
        loads.incrementAndGet();
        dbCapacity.acquireUninterruptibly();
        try { Thread.sleep(200); return "banner"; }
        catch (InterruptedException e) { throw new RuntimeException(e); }
        finally { dbCapacity.release(); }
    }

    static String naiveGet(String key) {
        Entry e = cache.get(key);
        if (e != null && e.expiresAt() > System.currentTimeMillis()) return e.value();
        String v = loadFromDb();
        cache.put(key, new Entry(v, System.currentTimeMillis() + 1000)); // TTL 1 giây
        return v;
    }

    static void run(String name, Function<String, String> get) throws Exception {
        cache.clear(); loads.set(0);
        var latencies = new ConcurrentLinkedQueue<Long>();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int tick = 0; tick < 500; tick++) {            // 5 giây, mỗi 10 ms bắn 20 request ≈ 2.000 req/s
                for (int i = 0; i < 20; i++) pool.submit(() -> {
                    long t = System.nanoTime();
                    get.apply("home");
                    latencies.add((System.nanoTime() - t) / 1_000_000);
                });
                Thread.sleep(10);
            }
        }
        var sorted = latencies.stream().sorted().toList();
        System.out.printf("%-14s loads=%d  p50=%d ms  p99=%d ms%n", name, loads.get(),
                sorted.get(sorted.size() / 2), sorted.get(sorted.size() * 99 / 100));
    }

    public static void main(String[] args) throws Exception {
        run("naive", Stampede::naiveGet);
        // TODO: run("single-flight", Stampede::singleFlightGet);
        // TODO: run("soft-ttl", Stampede::softTtlGet);
    }
}
```

**Dự đoán trước khi chạy** (ghi vào `my-notes.md`): 2.000 req/s, nạp 200 ms, 5 giây với TTL 1 giây. Bản naive nạp bao nhiêu lần? Tự tính bằng công thức §3.1, rồi giải thích vì sao số thật *lớn hơn* (gợi ý: `dbCapacity`).

**Việc của bạn:**
1. Chạy bản naive, ghi số.
2. Viết `singleFlightGet` dùng lớp ở README §4.2.
3. Viết `softTtlGet`: hạn mềm 1 giây, hạn cứng 5 giây.

## 2. Avalanche và jitter
Viết `Avalanche.java`: 10.000 key được nạp lúc `t = 0` với TTL 10 giây. In số key hết hạn trong từng giây từ 0 đến 15, với TTL cố định và với `10 + random(0..3)` giây. Vẽ histogram bằng ký tự `#`.

**Dự đoán:** cột cao nhất trong mỗi trường hợp?

## 3. Tùy chọn: Redis thật + k6
Chạy API của lab ARCH-06, đặt `lab.cache-ttl=5s`, rồi:
```javascript
import http from 'k6/http';
export const options = { vus: 200, duration: '30s' };
export default () => http.get('http://localhost:8080/products/1');
```
So `dbReads` ở `/cache-stats` trước và sau khi thêm `SingleFlight` vào `ProductService.find`.

## 4. Kết quả của bạn
| Bản | Dự đoán số lần nạp | Đo được | p50 | p99 |
| :--- | ---: | ---: | ---: | ---: |
| naive | | | | |
| single-flight | | | | |
| hạn mềm | | | | |

**Kỳ vọng về xu hướng:** naive nạp hàng trăm tới hàng nghìn lần; single-flight khoảng một lần mỗi chu kỳ; hạn mềm tương tự nhưng p99 gần 0 vì không ai phải chờ (trừ lần đầu tiên).

## 5. Khi kết quả không như kỳ vọng
- Single-flight vẫn nạp 2–3 lần mỗi chu kỳ → bạn đã đọc lại cache bên trong loader chưa?
- Chương trình không kết thúc → loader ném lỗi mà future không được hoàn thành. Chụp thread dump bằng `jstack`.
- p99 của hạn mềm vẫn 200 ms → bạn đang nạp ngay trên thread của request, chưa đưa sang nền.
