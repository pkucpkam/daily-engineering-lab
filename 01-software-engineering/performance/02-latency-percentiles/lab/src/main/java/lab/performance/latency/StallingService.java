package lab.performance.latency;

/**
 * Một server FIFO một luồng, mô phỏng bằng thời gian ảo (µs) để kết quả tất định trên mọi máy.
 * Bình thường mỗi request tốn {@code serviceUs}. Cứ mỗi {@code stallEveryUs} server "đứng hình"
 * {@code stallUs} (giống một GC pause stop-the-world hoặc một lần lock DB): mọi request đến trong lúc đó phải chờ.
 */
public final class StallingService {
    private final long serviceUs;
    private final long stallEveryUs;
    private final long stallUs;
    private long freeAtUs;

    public StallingService(long serviceUs, long stallEveryUs, long stallUs) {
        this.serviceUs = serviceUs;
        this.stallEveryUs = stallEveryUs;
        this.stallUs = stallUs;
    }

    /** Request đến server lúc {@code arrivalUs}; trả về thời điểm hoàn thành. */
    public long serve(long arrivalUs) {
        long start = Math.max(arrivalUs, freeAtUs);            // chờ request trước (hàng đợi FIFO)
        long windowStart = (start / stallEveryUs) * stallEveryUs;
        if (start >= windowStart && start < windowStart + stallUs && windowStart > 0) {
            start = windowStart + stallUs;                      // server đang đứng hình → chờ hết pause
        }
        freeAtUs = start + serviceUs;
        return freeAtUs;
    }
}
