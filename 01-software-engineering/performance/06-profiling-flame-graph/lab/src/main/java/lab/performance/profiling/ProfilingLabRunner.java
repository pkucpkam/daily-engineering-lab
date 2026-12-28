package lab.performance.profiling;

import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * PERF-06: chạy OrderService với 8 worker trong vài giây, lấy mẫu stack, in "hot spot" theo CPU và theo wall-clock.
 *   mvn -q compile exec:java                          → cấu hình SLOW + sampler
 *   mvn -q compile exec:java -Dexec.args="fixed"      → cấu hình FIXED
 *   mvn -q compile exec:java -Dexec.args="slow"       → chỉ SLOW, 20 giây (để gắn JFR / async-profiler)
 * Profiler thật (JFR / async-profiler): xem lab/README.md.
 */
public final class ProfilingLabRunner {

    public static final int THREADS = 8;
    public static final long AUDIT_IO_MICROS = 300;

    public record RunResult(double throughput, PoorMansSampler sampler) {
    }

    public static RunResult run(OrderService.Options opt, int seconds, boolean sample) throws Exception {
        OrderService svc = new OrderService(opt, AUDIT_IO_MICROS);
        // Warmup JIT, bỏ phần chờ I/O: trên Windows parkNanos(300µs) có thể ngủ tới ~15ms, 5.000 lần là hơn một phút.
        OrderService warmup = new OrderService(opt, 0);
        for (int i = 0; i < 5_000; i++) warmup.handle(OrderService.sampleOrder(i));

        AtomicBoolean stop = new AtomicBoolean();
        AtomicLong done = new AtomicLong();
        CountDownLatch finished = new CountDownLatch(THREADS);
        PoorMansSampler sampler = sample ? new PoorMansSampler("worker-", 5) : null;
        long t0 = System.nanoTime();
        for (int w = 0; w < THREADS; w++) {
            int seed = w * 1_000_000;
            Thread.ofPlatform().name("worker-" + w).start(() -> {
                int i = seed;
                while (!stop.get()) {
                    svc.handle(OrderService.sampleOrder(i++));
                    done.incrementAndGet();
                }
                finished.countDown();
            });
        }
        Thread.sleep(seconds * 1_000L);
        stop.set(true);
        finished.await();
        double secs = (System.nanoTime() - t0) / 1e9;
        if (sampler != null) sampler.close();
        return new RunResult(done.get() / secs, sampler);
    }

    static void report(String title, RunResult r) throws Exception {
        System.out.printf("== %s: %,.0f đơn/s (%d thread)%n", title, r.throughput(), THREADS);
        if (r.sampler() == null) return;
        PoorMansSampler s = r.sampler();
        String[][] suspects = {
                {"regex (Pattern.compile)", "Pattern.compile"},
                {"Jackson: new ObjectMapper()", "ObjectMapper.<init>"},
                {"Jackson: serialize", "writeValueAsString"},
                {"audit (lock + I/O)", "OrderService.audit"},
        };
        System.out.println("   khung (inclusive)              CPU profile   wall-clock profile");
        for (String[] sp : suspects) {
            System.out.printf("   %-30s %9.1f%%   %9.1f%%%n", sp[0],
                    s.inclusivePercent(PoorMansSampler.Mode.CPU, sp[1]),
                    s.inclusivePercent(PoorMansSampler.Mode.WALL, sp[1]));
        }
        String tag = title.startsWith("SLOW") ? "slow" : "fixed";
        s.writeCollapsed(PoorMansSampler.Mode.CPU, Path.of("target", "profile-" + tag + "-cpu.collapsed"));
        s.writeCollapsed(PoorMansSampler.Mode.WALL, Path.of("target", "profile-" + tag + "-wall.collapsed"));
        System.out.println("   collapsed stacks: target/profile-" + tag + "-{cpu,wall}.collapsed");
    }

    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0] : "all";
        if (mode.equals("slow")) {                       // dùng khi gắn profiler ngoài (JFR, async-profiler)
            report("SLOW", run(OrderService.Options.SLOW, 20, true));
            return;
        }
        boolean fixedOnly = mode.equals("fixed");
        if (!fixedOnly) {
            report("SLOW", run(OrderService.Options.SLOW, 8, true));
            report("chỉ sửa CPU (regex + ObjectMapper)", run(new OrderService.Options(true, true, false), 5, false));
            report("chỉ sửa lock audit", run(new OrderService.Options(false, false, true), 5, false));
        }
        report("FIXED (cả ba)", run(OrderService.Options.FIXED, fixedOnly ? 8 : 5, fixedOnly));
    }
}
