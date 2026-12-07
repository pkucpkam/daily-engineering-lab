package lab.database.pool;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PoolLabTest {

    static EmbeddedPostgres pg;

    @BeforeAll
    static void start() throws Exception {
        pg = EmbeddedPostgres.builder().start();
    }

    @AfterAll
    static void stop() throws Exception {
        pg.close();
    }

    @Test
    void newPhysicalConnectionIsOrdersOfMagnitudeSlowerThanPooled() throws Exception {
        var c = PoolLab.connectionCost(pg, 10);
        assertThat(c.distinctBackendPids()).isEqualTo(10); // mỗi connection mới = 1 process mới
        assertThat(c.newPhysicalMsAvg() * 1000).isGreaterThan(c.pooledMicrosAvg() * 50);
    }

    @Test
    void exhaustionLooksBusyFromAppButIdleFromDb() throws Exception {
        var e = PoolLab.exhaustion(pg);
        assertThat(e.timedOut()).isGreaterThan(20);
        assertThat(e.peakActive()).isEqualTo(5);
        assertThat(e.peakThreadsAwaiting()).isGreaterThan(20);
        assertThat(e.dbActiveSessions()).isEqualTo(5);
        assertThat(e.dbWaitEvent()).isEqualTo("PgSleep");
        assertThat(e.firstError()).contains("Connection is not available, request timed out after");
    }

    @Test
    void leakedConnectionsStarvePool() throws Exception {
        var l = PoolLab.leak(pg);
        assertThat(l.nextBorrowTimedOut()).isTrue();
        assertThat(l.activeAfter()).isEqualTo(3);
        assertThat(l.elapsedMs()).isBetween(600L, 2000L);
    }

    @Test
    void cpuBoundThroughputDoesNotImproveWithHugePool() throws Exception {
        String sql = PoolLabRunner.CPU_SQL;
        int cores = Runtime.getRuntime().availableProcessors();
        var right = PoolLab.sizing(pg, "CPU", sql, cores, 100, 800);
        var huge = PoolLab.sizing(pg, "CPU", sql, 100, 100, 800);
        // CPU đã bão hòa ở pool = số core: pool lớn hơn KHÔNG tăng throughput, chỉ làm từng query chậm đi
        assertThat(huge.rps()).isLessThan(right.rps() * 1.15);
        assertThat(huge.p50()).isGreaterThan(right.p50() * 3);
    }

    @Test
    void waitBoundThroughputScalesWithPool() throws Exception {
        var small = PoolLab.sizing(pg, "WAIT", PoolLabRunner.WAIT_SQL, 4, 100, 400);
        var large = PoolLab.sizing(pg, "WAIT", PoolLabRunner.WAIT_SQL, 40, 100, 400);
        assertThat(large.rps()).isGreaterThan(small.rps() * 4);
    }
}
