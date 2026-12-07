package lab.database.pool.solutions;

import com.zaxxer.hikari.HikariDataSource;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import lab.database.pool.PoolLab;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLTransientConnectionException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lời giải E8 — bulkhead: báo cáo chậm (2s/query) dùng chung pool với API OLTP (5ms/query) làm API
 * timeout hàng loạt. Tách 2 pool → báo cáo chỉ làm cạn pool của chính nó.
 */
class BulkheadPoolSolutionTest {

    static EmbeddedPostgres pg;

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    record OltpStats(int ok, int timeouts, long p99) {
    }

    static OltpStats run(DataSource reportPool, DataSource oltpPool) throws Exception {
        AtomicBoolean stop = new AtomicBoolean();
        ExecutorService reports = Executors.newFixedThreadPool(12);
        for (int i = 0; i < 12; i++) { // 12 người cùng bấm "xuất báo cáo"
            reports.submit(() -> {
                while (!stop.get()) {
                    try (Connection c = reportPool.getConnection(); Statement st = c.createStatement()) {
                        st.execute("SELECT pg_sleep(2)");
                    } catch (SQLTransientConnectionException ignored) {
                        // pool báo cáo cạn → báo cáo chờ/timeout, chấp nhận được
                    }
                }
                return null;
            });
        }
        Thread.sleep(300);
        ExecutorService api = Executors.newFixedThreadPool(20);
        List<Future<long[]>> fs = new ArrayList<>();
        for (int t = 0; t < 20; t++) {
            fs.add(api.submit(() -> {
                long[] lat = new long[25];
                for (int i = 0; i < 25; i++) {
                    long s = System.nanoTime();
                    try (Connection c = oltpPool.getConnection(); Statement st = c.createStatement()) {
                        st.execute("SELECT pg_sleep(0.005)");
                        lat[i] = (System.nanoTime() - s) / 1_000_000;
                    } catch (SQLTransientConnectionException e) {
                        lat[i] = -1; // timeout
                    }
                }
                return lat;
            }));
        }
        List<Long> all = new ArrayList<>();
        int timeouts = 0;
        for (Future<long[]> f : fs) {
            for (long v : f.get(120, TimeUnit.SECONDS)) {
                if (v < 0) {
                    timeouts++;
                } else {
                    all.add(v);
                }
            }
        }
        stop.set(true);
        api.shutdown();
        reports.shutdownNow();
        long[] sorted = all.stream().mapToLong(Long::longValue).toArray();
        Arrays.sort(sorted);
        long p99 = sorted.length == 0 ? -1 : sorted[(int) (sorted.length * 0.99)];
        return new OltpStats(sorted.length, timeouts, p99);
    }

    @Test
    void separatePoolsProtectOltpFromSlowReports() throws Exception {
        OltpStats shared;
        try (HikariDataSource one = PoolLab.pool(pg, 10, 1000, 0)) {
            shared = run(one, one);
        }
        OltpStats isolated;
        try (HikariDataSource reportPool = PoolLab.pool(pg, 3, 1000, 0);
             HikariDataSource oltpPool = PoolLab.pool(pg, 7, 1000, 0)) {
            isolated = run(reportPool, oltpPool);
        }
        System.out.println("[E8] shared pool(10)       : " + shared);
        System.out.println("[E8] report(3) + oltp(7)   : " + isolated);
        assertThat(shared.timeouts()).isPositive();
        assertThat(isolated.timeouts()).isZero();
        assertThat(isolated.ok()).isEqualTo(500);
        assertThat(isolated.p99()).isLessThan(1000); // luôn dưới connectionTimeout
    }
}
