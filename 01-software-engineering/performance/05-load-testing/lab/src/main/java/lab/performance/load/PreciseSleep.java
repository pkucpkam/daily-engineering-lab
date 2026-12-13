package lab.performance.load;

import java.util.concurrent.locks.LockSupport;

/**
 * Ngủ chính xác tới mức ~µs trên mọi OS.
 * parkNanos/Thread.sleep trên Windows bị làm tròn theo timer của OS (mặc định ~15,6ms): park 20ms có thể thành 31ms.
 * Cách làm: đo độ phân giải park một lần lúc khởi động, park cho phần lớn thời gian, spin phần cuối.
 */
public final class PreciseSleep {

    /**
     * Độ trễ đánh thức tệ nhất đo được của parkNanos(1ms), cộng biên an toàn.
     * Windows: độ phân giải timer là TOÀN CỤC và đổi theo process khác (trình duyệt, IDE xin 1ms rồi trả lại 15,6ms),
     * nên đo lúc khởi động không đủ tin — luôn giả định trường hợp xấu 15,6ms.
     */
    static final long SPIN_THRESHOLD_NANOS = Math.max(measureParkGranularity(),
            System.getProperty("os.name", "").startsWith("Windows") ? 16_000_000L : 0L) + 500_000;

    private static long measureParkGranularity() {
        long worst = 0;
        for (int i = 0; i < 10; i++) {
            long t0 = System.nanoTime();
            LockSupport.parkNanos(1_000_000);
            worst = Math.max(worst, System.nanoTime() - t0);
        }
        return worst;
    }

    public static void sleepUntil(long deadlineNanos) {
        long remaining;
        while ((remaining = deadlineNanos - System.nanoTime()) > SPIN_THRESHOLD_NANOS) {
            LockSupport.parkNanos(remaining - SPIN_THRESHOLD_NANOS);
        }
        while (System.nanoTime() < deadlineNanos) {
            Thread.onSpinWait();
        }
    }

    public static void sleepNanos(long nanos) {
        sleepUntil(System.nanoTime() + nanos);
    }

    private PreciseSleep() {
    }
}
