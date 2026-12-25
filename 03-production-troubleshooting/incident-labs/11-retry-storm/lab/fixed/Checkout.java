import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** BẢN ĐÃ SỬA. checkout -> pricing -> tax. Service tax chậm lên trong 4 giây. Chạy: java Checkout.java */
public class Checkout {
    static final int USERS_PER_SECOND = 50;
    static final int TAX_CAPACITY = 20;                  // tax xử lý tối đa 20 request cùng lúc
    static volatile long taxLatency = 50;                // ms

    static final Semaphore taxWorkers = new Semaphore(TAX_CAPACITY);
    static final AtomicInteger users = new AtomicInteger(), ok = new AtomicInteger(), failed = new AtomicInteger();
    static final AtomicInteger callsToPricing = new AtomicInteger(), callsToTax = new AtomicInteger(), taxCompleted = new AtomicInteger();
    static final AtomicInteger queuedAtTax = new AtomicInteger();
    static final ExecutorService network = Executors.newVirtualThreadPerTaskExecutor();

    static final int MAX_TOKENS = 100;                   // 10 token = 1 lần retry
    static final AtomicInteger retryTokens = new AtomicInteger(MAX_TOKENS);

    interface Call { String run() throws Exception; }

    /** HTTP client: chờ tối đa timeout, thử lại ngay khi lỗi. Server KHÔNG biết client đã bỏ đi. */
    static String callWithRetry(Call call, long timeoutMs, int attempts) throws Exception {
        Exception last = null;
        retryTokens.updateAndGet(tokens -> Math.min(MAX_TOKENS, tokens + 1));                // mỗi request nạp 0,1 lượt
        for (int attempt = 1; attempt <= attempts; attempt++) {
            if (attempt > 1) {
                if (retryTokens.getAndUpdate(tokens -> tokens >= 10 ? tokens - 10 : tokens) < 10) break;  // hết budget
                long cap = Math.min(1000, 100L << (attempt - 2));
                Thread.sleep(ThreadLocalRandom.current().nextLong(cap + 1));                 // full jitter
            }
            Future<String> response = network.submit(call::run);
            try {
                return response.get(timeoutMs, TimeUnit.MILLISECONDS);
            } catch (TimeoutException | ExecutionException e) {
                last = e;
            }
        }
        throw last;
    }

    static String tax() throws Exception {
        callsToTax.incrementAndGet();
        if (!taxWorkers.tryAcquire()) throw new RejectedExecutionException("503 tax quá tải");  // load shedding: không nhận việc làm không kịp
        try { Thread.sleep(taxLatency); taxCompleted.incrementAndGet(); return "VAT"; } finally { taxWorkers.release(); }
    }

    static String pricing() throws Exception {
        callsToPricing.incrementAndGet();
        return callWithRetry(Checkout::tax, 300, 1);     // tầng giữa KHÔNG retry
    }

    static String checkout() throws Exception {
        return callWithRetry(Checkout::pricing, 400, 2); // chỉ tầng ngoài cùng retry, có backoff + budget
    }

    public static void main(String[] args) throws Exception {
        for (int second = 1; second <= 16; second++) {
            if (second == 3) { taxLatency = 1500; System.out.println("--- tax chậm lên 1500 ms (DB của tax đang vacuum)"); }
            if (second == 7) { taxLatency = 50;   System.out.println("--- tax trở lại 50 ms"); }
            for (int i = 0; i < USERS_PER_SECOND; i++) {
                users.incrementAndGet();
                network.submit(() -> {
                    try { callWithRetry(Checkout::checkout, 3500, 1); ok.incrementAndGet(); } catch (Exception e) { failed.incrementAndGet(); }
                });
                Thread.sleep(1000 / USERS_PER_SECOND);
            }
            System.out.printf("t=%2ds users=%d ok=%3d failed=%3d | ->pricing=%3d ->tax=%4d | tax xong=%4d, hàng đợi tax=%4d%n",
                    second, users.getAndSet(0), ok.getAndSet(0), failed.getAndSet(0), callsToPricing.getAndSet(0),
                    callsToTax.getAndSet(0), taxCompleted.getAndSet(0), queuedAtTax.get());
        }
        System.exit(0);
    }
}
