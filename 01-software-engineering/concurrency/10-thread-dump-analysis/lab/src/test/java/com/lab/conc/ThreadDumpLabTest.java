package com.lab.conc;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ThreadDumpLabTest {

    private static final String SAMPLE_DUMP = """
            "http-nio-8080-exec-1" #31 daemon prio=5 os_prio=0 tid=0x01 nid=0x1f waiting on condition
               java.lang.Thread.State: WAITING (parking)
                at jdk.internal.misc.Unsafe.park(Native Method)
                - parking to wait for  <0x0000000701001100> (a java.util.concurrent.Semaphore$FairSync)
                at com.zaxxer.hikari.pool.HikariPool.getConnection(HikariPool.java:162)

            "order-lock-owner" #35 daemon prio=5 os_prio=0 tid=0x02 nid=0x23 waiting on condition
               java.lang.Thread.State: TIMED_WAITING (sleeping)
                at java.lang.Thread.sleep(Native Method)
                - locked <0x0000000702223330> (a java.lang.Object)

            "payment-blocked-1" #36 daemon prio=5 os_prio=0 tid=0x03 nid=0x24 waiting for monitor entry
               java.lang.Thread.State: BLOCKED (on object monitor)
                at com.app.OrderService.charge(OrderService.java:42)
                - waiting to lock <0x0000000702223330> (a java.lang.Object)

            "regex-cpu-spinner" #40 daemon prio=5 os_prio=0 tid=0x04 nid=0x28 runnable
               java.lang.Thread.State: RUNNABLE
                at java.util.regex.Pattern$Branch.match(Pattern.java:4700)
            """;

    @Test
    void analyzerCountsStatesFindsLockOwnerAndDetectsHikariWaiter() {
        var summary = ThreadDumpAnalyzer.parse(SAMPLE_DUMP);

        assertThat(summary.stateCounts().get("WAITING")).isEqualTo(1);
        assertThat(summary.stateCounts().get("TIMED_WAITING")).isEqualTo(1);
        assertThat(summary.stateCounts().get("BLOCKED")).isEqualTo(1);
        assertThat(summary.stateCounts().get("RUNNABLE")).isEqualTo(1);
        assertThat(summary.hikariWaiters()).isEqualTo(1);
        assertThat(summary.lockOwnersByAddress().get("0x0000000702223330")).isEqualTo("order-lock-owner");
    }

    @Test
    void threeSnapshotCorrelationFlagsUnchangedStuckThreads() {
        var d1 = ThreadDumpAnalyzer.parse(SAMPLE_DUMP);
        var d2 = ThreadDumpAnalyzer.parse(SAMPLE_DUMP);
        var d3 = ThreadDumpAnalyzer.parse(SAMPLE_DUMP);

        var stuck = ThreadDumpAnalyzer.findConsistentlyStuckThreads(d1, d2, d3);
        assertThat(stuck).hasSize(4);
        assertThat(stuck).anyMatch(s -> s.startsWith("http-nio-8080-exec-1 [WAITING"));
        assertThat(stuck).anyMatch(s -> s.startsWith("payment-blocked-1 [BLOCKED"));
        assertThat(stuck).anyMatch(s -> s.startsWith("regex-cpu-spinner [RUNNABLE"));
    }
}
