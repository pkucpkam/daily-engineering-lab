package lab.performance.load;

import org.HdrHistogram.Histogram;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Load generator tối giản, đủ để thấy khác biệt open vs closed model.
 * Công cụ thật: k6 (scripts/*.js), Gatling, wrk2 — cùng ý tưởng.
 */
public final class LoadGenerator {

    public record StepResult(String label, double offeredRate, double achievedRate, long ok, long errors,
                             double p50Ms, double p99Ms, double maxMs, int serverPoolWaitingPeak,
                             double p99SuccessMs) {
    }

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .executor(Executors.newVirtualThreadPerTaskExecutor())
            .build();
    private final URI uri;
    private final SampleApi serverForMetrics;   // có thể null khi bắn vào server ở ngoài

    public LoadGenerator(URI uri, SampleApi serverForMetrics) {
        this.uri = uri;
        this.serverForMetrics = serverForMetrics;
    }

    private HttpRequest request() {
        return HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(5)).GET().build();
    }

    /**
     * OPEN model (k6 constant-arrival-rate): request đến theo lịch, không chờ request trước.
     * Latency đo từ thời điểm LẼ RA gửi → không có coordinated omission (PERF-02).
     */
    public StepResult open(double ratePerSec, Duration duration) {
        Histogram h = new Histogram(60_000_000L, 3);
        Histogram hOk = new Histogram(60_000_000L, 3);
        AtomicLong ok = new AtomicLong();
        AtomicLong err = new AtomicLong();
        ConcurrentLinkedQueue<CompletableFuture<?>> pending = new ConcurrentLinkedQueue<>();
        long intervalNanos = (long) (1e9 / ratePerSec);
        long start = System.nanoTime();
        long end = start + duration.toNanos();
        int peakWaiting = 0;
        for (long i = 0; ; i++) {
            long intended = start + i * intervalNanos;
            if (intended >= end) break;
            PreciseSleep.sleepUntil(intended);
            pending.add(client.sendAsync(request(), HttpResponse.BodyHandlers.discarding())
                    .whenComplete((resp, ex) -> {
                        long us = (System.nanoTime() - intended) / 1_000;
                        synchronized (h) {
                            h.recordValue(Math.min(us, 60_000_000L));
                        }
                        if (ex == null && resp.statusCode() == 200) {
                            ok.incrementAndGet();
                            synchronized (hOk) {
                                hOk.recordValue(Math.min(us, 60_000_000L));
                            }
                        } else {
                            err.incrementAndGet();
                        }
                    }));
            if (serverForMetrics != null && (i & 15) == 0) {
                peakWaiting = Math.max(peakWaiting, serverForMetrics.dbPoolWaiting());
            }
        }
        CompletableFuture.allOf(pending.toArray(new CompletableFuture[0])).exceptionally(t -> null).join();
        // throughput = số request THÀNH CÔNG / thời gian tới khi request cuối cùng xong (không phải thời gian gửi)
        double seconds = (System.nanoTime() - start) / 1e9;
        return result("open " + (int) ratePerSec + " req/s", ratePerSec, ok.get() / seconds, ok.get(), err.get(), h, hOk, peakWaiting);
    }

    /**
     * CLOSED model (k6 constant-vus): N "user" mỗi người gửi → chờ trả lời → gửi tiếp (không think time).
     * Tải tự giảm khi server chậm — server không bao giờ thấy quá N request cùng lúc.
     */
    public StepResult closed(int users, Duration duration) {
        Histogram h = new Histogram(60_000_000L, 3);
        Histogram hOk = new Histogram(60_000_000L, 3);
        AtomicLong ok = new AtomicLong();
        AtomicLong err = new AtomicLong();
        long end = System.nanoTime() + duration.toNanos();
        long start = System.nanoTime();
        int[] peak = {0};
        try (var vus = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int u = 0; u < users; u++) {
                vus.submit(() -> {
                    while (System.nanoTime() < end) {
                        long t0 = System.nanoTime();
                        try {
                            HttpResponse<Void> r = client.send(request(), HttpResponse.BodyHandlers.discarding());
                            if (r.statusCode() == 200) {
                                ok.incrementAndGet();
                                long okUs = (System.nanoTime() - t0) / 1_000;
                                synchronized (hOk) {
                                    hOk.recordValue(Math.min(okUs, 60_000_000L));
                                }
                            } else {
                                err.incrementAndGet();
                            }
                        } catch (Exception e) {
                            err.incrementAndGet();
                        }
                        long us = (System.nanoTime() - t0) / 1_000;
                        synchronized (h) {
                            h.recordValue(Math.min(us, 60_000_000L));
                        }
                        if (serverForMetrics != null) {
                            synchronized (peak) {
                                peak[0] = Math.max(peak[0], serverForMetrics.dbPoolWaiting());
                            }
                        }
                    }
                    return null;
                });
            }
        }
        double seconds = (System.nanoTime() - start) / 1e9;
        return result("closed " + users + " VU", Double.NaN, ok.get() / seconds, ok.get(), err.get(), h, hOk, peak[0]);
    }

    private static StepResult result(String label, double offered, double achieved, long ok, long err, Histogram h, Histogram hOk, int peak) {
        return new StepResult(label, offered, achieved, ok, err,
                h.getValueAtPercentile(50) / 1000.0, h.getValueAtPercentile(99) / 1000.0, h.getMaxValue() / 1000.0, peak,
                hOk.getTotalCount() == 0 ? 0 : hOk.getValueAtPercentile(99) / 1000.0);
    }
}
