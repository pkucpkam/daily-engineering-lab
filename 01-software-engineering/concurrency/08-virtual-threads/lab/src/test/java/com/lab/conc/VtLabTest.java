package com.lab.conc;

import org.junit.jupiter.api.Test;

import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

class VtLabTest {

    @Test
    void virtualThreadsBeatFixedPlatformPoolOnHighConcurrencyBlockingIo() throws Exception {
        var platform = VirtualThreadBenchmarks.runSimulatedIoRequests(
                "platform", Executors.newFixedThreadPool(100), 1_000, 30, 0);
        var virtual = VirtualThreadBenchmarks.runSimulatedIoRequests(
                "virtual", Executors.newVirtualThreadPerTaskExecutor(), 1_000, 30, 0);

        // 1,000 tasks on 100 threads x 30ms requires >= 300ms; virtual threads finish in ~1-2 batches
        assertThat(platform.elapsedMs()).isGreaterThanOrEqualTo(250);
        assertThat(virtual.elapsedMs()).isLessThan(platform.elapsedMs());
        // Demonstrates ThreadLocal multiplication pitfall: 1 ThreadLocal instance per virtual thread!
        assertThat(virtual.threadLocalObjectsCreated()).isEqualTo(1_000);
        assertThat(platform.threadLocalObjectsCreated()).isLessThanOrEqualTo(100);
    }

    @Test
    void virtualThreadsDoNotBypassDbConnectionPoolBottleneck() throws Exception {
        // 100 requests x 25ms SQL, DB pool size = 10 -> minimum theoretical time = 10 * 25 = 250ms
        var virtualWithDbCap = VirtualThreadBenchmarks.runSimulatedIoRequests(
                "vt-db-capped", Executors.newVirtualThreadPerTaskExecutor(), 100, 25, 10);

        assertThat(virtualWithDbCap.elapsedMs()).isGreaterThanOrEqualTo(200);
        assertThat(virtualWithDbCap.requestCount()).isEqualTo(100);
    }
}
