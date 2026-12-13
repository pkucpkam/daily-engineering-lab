package lab.performance.measure;

import java.util.Map;

/**
 * Điều tra endpoint chậm theo checklist: baseline (RED) → phân rã theo giai đoạn → so hai cách "tối ưu".
 * Chạy: mvn -q compile exec:java
 */
public final class MeasureFirstRunner {

    /** 200 khách, mỗi khách quay lại trung bình mỗi ~200ms (ảo). */
    public static final int CUSTOMERS = 200;
    /**
     * TTL cấu hình nhầm: `customer.cache.ttl=3000` — người viết tưởng đơn vị là giây (50 phút) nhưng code hiểu là ms.
     * Cache kiểu expire-after-write: mỗi khách miss 1 lần mỗi chu kỳ ≈ TTL + 200ms → ~6% request miss.
     */
    public static final long BUGGY_TTL_MS = 3_000;
    public static final long FIXED_TTL_MS = 600_000;
    public static final long DOWNSTREAM_MS = 40;

    public static StageTimer run(OrderQuoteEndpoint ep, int requests) {
        for (int i = 0; i < 2_000; i++) {   // warmup JIT + làm nóng cache, không đo
            ep.handle(OrderQuoteEndpoint.randomCustomer(CUSTOMERS), "SKU-" + (i % 300), new StageTimer());
        }
        StageTimer t = new StageTimer();
        long before = ep.downstreamCalls();
        for (int i = 0; i < requests; i++) {
            ep.handle(OrderQuoteEndpoint.randomCustomer(CUSTOMERS), "SKU-" + (i % 300), t);
        }
        t.setDownstreamCalls(ep.downstreamCalls() - before);
        return t;
    }

    static void print(String title, StageTimer t) {
        System.out.println("== " + title);
        System.out.println("   " + t.summary());
        StringBuilder sb = new StringBuilder("   thời gian theo giai đoạn: ");
        for (Map.Entry<String, Double> e : t.stageShare().entrySet()) {
            sb.append(String.format("%s %.1f%%  ", e.getKey(), e.getValue()));
        }
        System.out.println(sb);
        System.out.printf("   gọi customer-service: %d lần (%.1f%% request)%n",
                t.downstreamCalls(), 100.0 * t.downstreamCalls() / t.histogram().getTotalCount());
    }

    public static void main(String[] args) {
        int n = args.length > 0 ? Integer.parseInt(args[0]) : 10_000;
        print("baseline", run(new OrderQuoteEndpoint(BUGGY_TTL_MS, DOWNSTREAM_MS, false), n));
        print("tối ưu render (nghi phạm)", run(new OrderQuoteEndpoint(BUGGY_TTL_MS, DOWNSTREAM_MS, true), n));
        print("sửa cache (TTL 10 phút)", run(new OrderQuoteEndpoint(FIXED_TTL_MS, DOWNSTREAM_MS, false), n));
    }
}
