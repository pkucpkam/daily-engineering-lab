package lab.performance.load;

import java.net.URI;
import java.time.Duration;

/**
 * PERF-05: tìm điểm gãy (knee) của SampleApi bằng open model tăng dần, rồi so với closed model.
 * Chạy: mvn -q compile exec:java    (khởi động API trên cổng ngẫu nhiên + bắn tải, ~1,5 phút)
 */
public final class LoadLabRunner {

    static String row(LoadGenerator.StepResult r) {
        return String.format("%-18s đạt %6.1f req/s  ok=%6d  lỗi=%5d  p50=%8.1fms  p99=%8.1fms  max=%8.1fms  p99 thành công=%8.1fms  pool chờ (đỉnh)=%3d",
                r.label(), r.achievedRate(), r.ok(), r.errors(), r.p50Ms(), r.p99Ms(), r.maxMs(), r.p99SuccessMs(),
                r.serverPoolWaitingPeak());
    }

    public static void main(String[] args) throws Exception {
        int stepSeconds = args.length > 0 ? Integer.parseInt(args[0]) : 8;
        try (SampleApi api = SampleApi.startDefault(0)) {
            URI uri = URI.create("http://127.0.0.1:" + api.port() + "/api/quote");
            LoadGenerator gen = new LoadGenerator(uri, api);
            gen.open(50, Duration.ofSeconds(3));                       // warmup, không in

            System.out.println("== Open model, tăng dần arrival rate (mỗi bậc " + stepSeconds + "s). Trần lý thuyết: 4 conn / 20ms = 200 req/s");
            for (int rate : new int[]{50, 100, 150, 175, 190, 200, 220, 260}) {
                System.out.println(row(gen.open(rate, Duration.ofSeconds(stepSeconds))));
                Thread.sleep(2_000);                                    // cho hàng đợi xả hết giữa các bậc
            }

            System.out.println();
            gen.closed(4, Duration.ofSeconds(2));                       // warmup closed model (kết nối, JIT phía client)
            System.out.println("== Closed model, tăng số VU (không think time)");
            for (int vus : new int[]{1, 2, 4, 8, 16, 32}) {
                System.out.println(row(gen.closed(vus, Duration.ofSeconds(Math.max(3, stepSeconds / 2)))));
            }
            System.out.println();
            System.out.println("server " + api.metricsText().replace('\n', ' '));
        }
    }
}
