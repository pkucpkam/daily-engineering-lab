package lab.architecture.tx;

import java.util.concurrent.locks.LockSupport;

/** Giả lập một lời gọi HTTP sang đối tác thanh toán (chậm). */
public class PartnerClient {
    private final long latencyMs;

    public PartnerClient(long latencyMs) {
        this.latencyMs = latencyMs;
    }

    public String charge(String orderId) {
        LockSupport.parkNanos(latencyMs * 1_000_000);
        return "PAID";
    }
}
