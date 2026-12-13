package lab.performance.latency;

import org.HdrHistogram.Histogram;

/**
 * Hai cách "bắn tải" cùng một mục tiêu: 100 req/s (mỗi 10ms một request) trong {@code durationUs}.
 */
public final class LoadGenerators {

    public static Histogram newHistogram() {
        return new Histogram(3_600_000_000L, 3);   // µs, tới 1 giờ, 3 chữ số có nghĩa
    }

    /**
     * ❌ Closed loop kiểu "đợi xong mới gửi tiếp" (JMeter/wrk thời đầu, vòng for tự viết).
     * Khi server đứng hình, generator cũng đứng theo → không gửi các request lẽ ra phải gửi
     * → chỉ đúng MỘT request ghi nhận latency cao. Đây là coordinated omission.
     * Latency đo từ lúc THỰC SỰ gửi (service time), không từ lúc lẽ ra phải gửi.
     */
    public static Histogram closedLoop(StallingService svc, long intervalUs, long durationUs) {
        Histogram h = newHistogram();
        long prevDone = 0;
        for (long i = 0; ; i++) {
            long scheduled = i * intervalUs;
            if (scheduled >= durationUs) break;
            long actualSend = Math.max(scheduled, prevDone);   // bị "phối hợp" với server
            long done = svc.serve(actualSend);
            h.recordValue(done - actualSend);
            prevDone = done;
        }
        return h;
    }

    /**
     * ✅ Open loop (k6 constant-arrival-rate, wrk2, Gatling injection open): request đến theo lịch,
     * bất kể server đang làm gì. Latency = hoàn thành − thời điểm LẼ RA phải gửi (intended start).
     */
    public static Histogram openLoop(StallingService svc, long intervalUs, long durationUs) {
        Histogram h = newHistogram();
        for (long i = 0; ; i++) {
            long intended = i * intervalUs;
            if (intended >= durationUs) break;
            long done = svc.serve(intended);
            h.recordValue(done - intended);
        }
        return h;
    }

    /**
     * Sửa hậu kỳ: dữ liệu closed loop, nhưng ghi bằng {@code recordValueWithExpectedInterval}.
     * Với mỗi giá trị lớn hơn interval, HdrHistogram tự "bù" các mẫu lẽ ra đã có:
     * v − interval, v − 2·interval, ... cho tới khi ≤ interval.
     */
    public static Histogram closedLoopCorrected(StallingService svc, long intervalUs, long durationUs) {
        Histogram h = newHistogram();
        long prevDone = 0;
        for (long i = 0; ; i++) {
            long scheduled = i * intervalUs;
            if (scheduled >= durationUs) break;
            long actualSend = Math.max(scheduled, prevDone);
            long done = svc.serve(actualSend);
            h.recordValueWithExpectedInterval(done - actualSend, intervalUs);
            prevDone = done;
        }
        return h;
    }

    private LoadGenerators() {
    }
}
