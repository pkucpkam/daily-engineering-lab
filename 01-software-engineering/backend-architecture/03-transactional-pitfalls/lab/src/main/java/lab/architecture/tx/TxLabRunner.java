package lab.architecture.tx;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/**
 * Cạm bẫy 5 bằng số: pool 2 connection, connectionTimeout 250ms, đối tác trả lời sau 300ms, 8 request đồng thời.
 *   mvn -q compile exec:java
 *   mvn -q compile exec:java -Dlab.partnerLatencyMs=100
 */
public final class TxLabRunner {

    public record Result(String label, int ok, int failed, long elapsedMs) {
        @Override
        public String toString() {
            return String.format("%-28s ok=%d  lỗi=%d  thời gian=%4dms", label, ok, failed, elapsedMs);
        }
    }

    public static ConfigurableApplicationContext start() {
        return new SpringApplicationBuilder(TxLabApp.class)
                .web(WebApplicationType.NONE)
                .properties("spring.main.banner-mode=off",
                        "logging.level.root=WARN",
                        "spring.datasource.url=jdbc:h2:mem:txlab;DB_CLOSE_DELAY=-1",
                        "spring.datasource.hikari.maximum-pool-size=2",
                        "spring.datasource.hikari.connection-timeout=250")
                .run();
    }

    public static Result run(ConfigurableApplicationContext ctx, String label, int requests,
                             BiConsumer<PaymentService, String> call) throws Exception {
        PaymentService svc = ctx.getBean(PaymentService.class);
        AtomicInteger ok = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        long t0 = System.nanoTime();
        try (ExecutorService pool = Executors.newFixedThreadPool(requests)) {
            List<Future<?>> fs = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                String id = label + "-" + i;
                fs.add(pool.submit(() -> {
                    try {
                        call.accept(svc, id);
                        ok.incrementAndGet();
                    } catch (RuntimeException e) {
                        failed.incrementAndGet();
                    }
                }));
            }
            for (Future<?> f : fs) f.get();
        }
        return new Result(label, ok.get(), failed.get(), (System.nanoTime() - t0) / 1_000_000);
    }

    public static void main(String[] args) throws Exception {
        try (var ctx = start()) {
            HikariDataSource ds = ctx.getBean(HikariDataSource.class);
            System.out.println("== Pool " + ds.getMaximumPoolSize() + " connection, connectionTimeout "
                    + ds.getConnectionTimeout() + "ms, đối tác " + Long.getLong("lab.partnerLatencyMs", 300)
                    + "ms, 8 request đồng thời");
            System.out.println(run(ctx, "gọi HTTP TRONG transaction", 8, PaymentService::payInsideTransaction));
            System.out.println(run(ctx, "gọi HTTP NGOÀI transaction", 8, PaymentService::payOutsideTransaction));
        }
    }
}
