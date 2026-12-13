package lab.architecture.restapi;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

/** Cổng thanh toán giả: đếm số lần thực sự trừ tiền — thước đo cho "retry có an toàn không". */
public class PaymentGateway {
    private final AtomicInteger charges = new AtomicInteger();
    private volatile long latencyMs;

    public PaymentGateway(long latencyMs) {
        this.latencyMs = latencyMs;
    }

    public void charge(String customerId, long amount) {
        LockSupport.parkNanos(latencyMs * 1_000_000);
        charges.incrementAndGet();
    }

    public int charges() {
        return charges.get();
    }

    public void setLatencyMs(long ms) {
        this.latencyMs = ms;
    }
}
