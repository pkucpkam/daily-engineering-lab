package lab.architecture.proxies;

import java.util.concurrent.atomic.AtomicInteger;

/** Đếm số lần interceptor của proxy thực sự chạy. */
public final class CallCounter {
    private final AtomicInteger intercepted = new AtomicInteger();

    public void hit() {
        intercepted.incrementAndGet();
    }

    public int intercepted() {
        return intercepted.get();
    }
}
