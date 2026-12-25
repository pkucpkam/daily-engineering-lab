# AI-07 · Lab — Đo token, tiền và độ trễ

> **Mục tiêu:** một gateway nhỏ đo chi phí theo tính năng, có timeout và dự phòng.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ✅ **Đã chạy** (Windows 11, i5-11400H, JDK 21, 2026-12-25) phần A. Phần B **chưa chạy kiểm chứng**.
> 💰 **Chi phí:** phần A **$0** (model giả). Phần B gọi API thật: vài cent.

## Phần A — Model giả, không cần khóa
`LlmGatewayLab.java`, chạy `java LlmGatewayLab.java`:
```java
import java.util.*;
import java.util.concurrent.*;

public class LlmGatewayLab {
    record Usage(int input, int cacheRead, int cacheWrite, int output) {}
    record Price(double input, double cacheRead, double cacheWrite, double output) {
        double cost(Usage u) {
            return (u.input() * input + u.cacheRead() * cacheRead + u.cacheWrite() * cacheWrite + u.output() * output) / 1_000_000;
        }
    }
    record Feature(String name, int requests, int stable, int variable, int output, boolean volatilePrefix) {}

    static final class Stats {
        final List<Long> latencies = new ArrayList<>();
        double cost;
        int fallbacks;
        long cacheRead;
        long totalInput;
    }

    static final Price PRICE = new Price(2.0, 0.10, 2.5, 10.0);   // USD mỗi MTok
    static final long DEADLINE_MS = 120;                          // 1 ms ở đây đóng vai 100 ms thật
    static final Set<String> CACHE = new HashSet<>();

    static Usage call(Feature f, int i, Random random) throws InterruptedException {
        long latency = 5 + f.output() / 20 + (random.nextInt(100) < 5 ? 200 : 0);   // 5% lời gọi chậm bất thường
        Thread.sleep(latency);
        String prefix = f.name() + (f.volatilePrefix() ? "#" + i : "");
        boolean hit = !CACHE.add(prefix);
        return new Usage(f.variable(), hit ? f.stable() : 0, hit ? 0 : f.stable(), f.output());
    }

    public static void main(String[] args) throws Exception {
        List<Feature> features = List.of(
                new Feature("chat", 300, 4000, 600, 250, false),
                new Feature("chat-timestamp", 300, 4000, 600, 250, true),
                new Feature("report", 40, 1000, 6000, 900, false),
                new Feature("classify", 600, 700, 200, 10, false));
        Random random = new Random(7);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            System.out.println("feature          req   p50ms  p95ms  cache%  fallback  $/1000req");
            for (Feature f : features) {
                Stats s = new Stats();
                for (int i = 0; i < f.requests(); i++) {
                    int n = i;
                    long start = System.nanoTime();
                    Future<Usage> future = pool.submit(() -> call(f, n, random));
                    try {
                        Usage u = future.get(DEADLINE_MS, TimeUnit.MILLISECONDS);
                        s.cost += PRICE.cost(u);
                        s.cacheRead += u.cacheRead();
                        s.totalInput += u.input() + u.cacheRead() + u.cacheWrite();
                    } catch (TimeoutException slow) {
                        future.cancel(true);
                        s.fallbacks++;
                    }
                    s.latencies.add((System.nanoTime() - start) / 1_000_000);
                }
                Collections.sort(s.latencies);
                int size = s.latencies.size();
                System.out.printf(Locale.ROOT, "%-15s %4d  %6d %6d  %5.0f  %8d  %9.2f%n", f.name(), size,
                        s.latencies.get(size / 2), s.latencies.get(size * 95 / 100),
                        100.0 * s.cacheRead / Math.max(1, s.totalInput), s.fallbacks, 1000 * s.cost / size);
            }
        }
    }
}
```
**Dự đoán trước khi chạy:** `chat-timestamp` đắt gấp mấy lần `chat`? Tính năng nào đắt nhất trên 1.000 request?

| Tính năng | Đoán $/1000 | Đo $/1000 | cache% | fallback |
| :--- | ---: | ---: | ---: | ---: |
| chat | | | | |
| chat-timestamp | | | | |
| report | | | | |
| classify | | | | |

Thử: `DEADLINE_MS = 60`. Tính năng nào chết hẳn? Một timeout chung cho mọi tính năng có hợp lý không?

Điểm lab *chưa* đúng thực tế: lời gọi bị hủy được tính $0. Ngoài đời, phần đã xử lý có thể vẫn tính tiền. Sửa để cộng tiền token vào cho các lần đó.

## Phần B — API thật (tùy chọn)
Dự án Maven với `com.anthropic:anthropic-java`; khóa đặt trong biến môi trường, không ghi vào code. Lấy `DocAssistant` ở [README §4.2](../README.md), tài liệu là vài README trong repo.
1. Gọi hai lần liền: `cacheReadInputTokens()` lần hai có khác 0 không? Nếu bằng 0, system prompt có đủ dài không?
2. Thêm `LocalDateTime.now()` vào system, gọi lại.
3. Đo TTFT với streaming và tổng thời gian không streaming.
4. Đưa số vào Micrometer: `llm.tokens{feature,kind}`, `llm.cost.usd{feature}`, `llm.latency{feature}`.

## Kỳ vọng
Phần A: `chat-timestamp` đắt hơn `chat` khoảng 3–4 lần dù nội dung gần như nhau; cache của nó bằng 0.

## Khi gặp lỗi
- Số latency nhảy nhiều: máy đang bận; xem cột chi phí, nó ổn định.
- 401 ở phần B: chưa có thông tin xác thực trong môi trường của terminal đang chạy.
