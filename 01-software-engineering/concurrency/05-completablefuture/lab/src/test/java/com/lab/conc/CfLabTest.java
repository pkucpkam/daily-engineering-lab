package com.lab.conc;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

class CfLabTest {

    private static final ExecutorService IO_POOL = Executors.newFixedThreadPool(8);

    @AfterAll
    static void shutdownPool() {
        IO_POOL.shutdownNow();
    }

    @Test
    void parallelAggregationIsSignificantlyFasterThanSequentialAndAppliesTimeoutFallback() {
        ParallelOrderAggregator.OrderAggregationResult res = ParallelOrderAggregator.aggregateOrder(
                "ORD-T1", "SKU-1",
                60,   // inventory (lookup + reserve)
                70,   // pricing
                true, // pricing fails -> exceptionally fallback
                250,  // fraud takes 250ms -> exceeds 80ms timeout -> completeOnTimeout
                80,
                IO_POOL);

        assertThat(res.inventory().warehouseId()).isEqualTo("VN-HCM-01:RESERVED");
        assertThat(res.pricing().source()).startsWith("cached-fallback:");
        assertThat(res.fraud().fromFallback()).isTrue();
        assertThat(res.fraud().riskLevel()).isEqualTo("REVIEW_FALLBACK");
        assertThat(res.wallClockMs()).isLessThan(180);
    }

    @Test
    void anyOfReturnsFastestReplica() {
        String winner = ParallelOrderAggregator.raceFastestReplica(140, 15, IO_POOL);
        assertThat(winner).isEqualTo("replica-vn");
    }

    @Test
    void blockingIoOnCommonPoolDelaysUnrelatedCommonPoolWork() throws InterruptedException {
        CommonPoolStarvationAndSwallowDemo.StarvationReport report =
                CommonPoolStarvationAndSwallowDemo.measureCommonPoolStarvation(150, IO_POOL);

        assertThat(report.commonPoolParallelism()).isGreaterThanOrEqualTo(1);
        assertThat(report.fastTaskOnDedicatedPoolMs()).isLessThan(report.fastTaskOnCommonPoolMs());
        assertThat(report.fastTaskOnCommonPoolMs()).isGreaterThanOrEqualTo(100);
    }

    @Test
    void unhandledFireAndForgetExceptionIsSwallowedByDefault() {
        CommonPoolStarvationAndSwallowDemo.ExceptionSwallowReport report =
                CommonPoolStarvationAndSwallowDemo.demonstrateExceptionHandling(IO_POOL);

        assertThat(report.fireAndForgetCompletedExceptionally()).isTrue();
        assertThat(report.fireAndForgetReachedUncaughtHandler()).isFalse();
        assertThat(report.whenCompletePreservedException()).isTrue();
        assertThat(report.exceptionallyFallbackValue()).isEqualTo("fallback:downstream-down");
    }
}
