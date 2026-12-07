package com.lab.conc;

import java.util.List;

/**
 * Entry point running all ThreadPoolExecutor state visualizations and sizing simulations.
 */
public final class ThreadPoolLabRunner {

    private ThreadPoolLabRunner() {
    }

    public static void main(String[] args) throws InterruptedException {
        int cpus = Runtime.getRuntime().availableProcessors();
        System.out.println("=== CONC-04: Thread Pool Internals Lab ===");
        System.out.printf("CPU cores: %d | Java: %s%n%n", cpus, System.getProperty("java.version"));

        System.out.println("[1] Trap: core=10, max=100, LinkedBlockingQueue(unbounded), burst=35 tasks:");
        List<ThreadPoolBehaviorVisualizer.SubmissionSnapshot> trap =
                ThreadPoolBehaviorVisualizer.runUnboundedFixedTrapDemo();
        for (ThreadPoolBehaviorVisualizer.SubmissionSnapshot s : trap) {
            if (s.taskNumber() == 1 || s.taskNumber() == 10 || s.taskNumber() == 11
                    || s.taskNumber() == 20 || s.taskNumber() == 35) {
                System.out.printf("  after task #%02d -> poolSize=%d, active=%d, queue=%d, largestPool=%d [%s]%n",
                        s.taskNumber(), s.poolSize(), s.activeCount(), s.queueSize(),
                        s.largestPoolSize(), s.status());
            }
        }
        System.out.println("  Summary: " + ThreadPoolBehaviorVisualizer.renderQueueExampleSummary(trap)
                + " (max=100 is DEAD CODE while queue is unbounded!)\n");

        System.out.println("[2] Bounded pool: core=2, max=5, ArrayBlockingQueue(4), burst=12 tasks:");
        List<ThreadPoolBehaviorVisualizer.SubmissionSnapshot> bounded =
                ThreadPoolBehaviorVisualizer.runBoundedScaleDemo();
        for (ThreadPoolBehaviorVisualizer.SubmissionSnapshot s : bounded) {
            System.out.printf("  task #%02d -> pool=%d, active=%d, queue=%d, largest=%d [%s]%n",
                    s.taskNumber(), s.poolSize(), s.activeCount(), s.queueSize(),
                    s.largestPoolSize(), s.status());
        }
        System.out.println("  Summary: " + ThreadPoolBehaviorVisualizer.renderQueueExampleSummary(bounded) + "\n");

        System.out.println("[3] Rejection Policies comparison (core=1, max=1, queue=1, 3rd task submitted):");
        for (ThreadPoolBehaviorVisualizer.RejectionObservation obs :
                ThreadPoolBehaviorVisualizer.compareRejectionPolicies()) {
            System.out.printf("  %-20s -> %s%n", obs.policyName(), obs.detail());
        }
        System.out.println();

        System.out.println("[4] CPU-bound sizing (48 heavy tasks) across thread counts:");
        for (PoolSizingSimulator.SizingMeasurement m :
                PoolSizingSimulator.measureCpuBound(48, 2_500_000, new int[]{2, 6, cpus, cpus * 4, cpus * 8})) {
            System.out.printf("  threads=%-3d -> %4d ms%n", m.poolThreads(), m.elapsedMs());
        }
        System.out.println();

        System.out.println("[5] IO-bound sizing (60 tasks x 20ms IO wait) - unbounded vs DB pool=10:");
        for (PoolSizingSimulator.SizingMeasurement m :
                PoolSizingSimulator.measureIoBound(60, 20, 0, new int[]{4, 12, 30, 60})) {
            System.out.printf("  %-34s threads=%-3d -> %4d ms%n", m.workload(), m.poolThreads(), m.elapsedMs());
        }
        for (PoolSizingSimulator.SizingMeasurement m :
                PoolSizingSimulator.measureIoBound(60, 20, 10, new int[]{4, 10, 30, 60})) {
            System.out.printf("  %-34s threads=%-3d -> %4d ms%n", m.workload(), m.poolThreads(), m.elapsedMs());
        }
    }
}
