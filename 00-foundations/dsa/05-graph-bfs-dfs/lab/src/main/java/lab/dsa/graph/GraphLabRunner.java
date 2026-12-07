package lab.dsa.graph;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Runner thực nghiệm cho DSA-05:
 * 1) Kahn Topological Sort + parallel build waves cho multi-module project
 * 2) Phát hiện circular dependency (chu trình có hướng) trong module graph
 * 3) Wait-For Graph deadlock detection + ThreadMXBean.findDeadlockedThreads() thật trên JVM.
 */
public final class GraphLabRunner {

    public static void main(String[] args) throws Exception {
        System.out.println("=== [1] Build Tool Topological Sort (Kahn's Algorithm + Parallel Waves) ===");
        Map<String, List<String>> validModules = new LinkedHashMap<>();
        validModules.put("common-model", List.of());
        validModules.put("common-security", List.of("common-model"));
        validModules.put("db-migration", List.of("common-model"));
        validModules.put("inventory-service", List.of("common-model", "db-migration"));
        validModules.put("payment-service", List.of("common-model", "common-security"));
        validModules.put("order-service", List.of("inventory-service", "payment-service"));
        validModules.put("api-gateway", List.of("common-security", "order-service"));

        var validPlan = ModuleBuildPlanner.planBuild(validModules);
        System.out.println("Build plan valid=" + validPlan.success());
        for (int i = 0; i < validPlan.parallelWaves().size(); i++) {
            System.out.printf("  Wave %d (build song song): %s%n", i + 1, validPlan.parallelWaves().get(i));
        }
        System.out.println("Linear order: " + validPlan.linearOrder());

        System.out.println("\n=== [2] Phat hien Circular Dependency (3-color DFS + Kahn mismatch) ===");
        Map<String, List<String>> cyclicModules = new LinkedHashMap<>(validModules);
        cyclicModules.put("common-security", List.of("common-model", "order-service"));
        var cyclicPlan = ModuleBuildPlanner.planBuild(cyclicModules);
        System.out.println("Build plan valid=" + cyclicPlan.success() + " | Cycle detected: " + cyclicPlan.cycleIfFailed());

        System.out.println("\n=== [3] Wait-For Graph Deadlock Detection & Real JVM ThreadMXBean ===");
        var dbWaits = List.of(
                new WaitForDeadlockDetector.LockWait("TX-101", "TX-102"),
                new WaitForDeadlockDetector.LockWait("TX-102", "TX-103"),
                new WaitForDeadlockDetector.LockWait("TX-103", "TX-101"),
                new WaitForDeadlockDetector.LockWait("TX-104", "TX-102")
        );
        System.out.println("DB Wait-For Graph cycle: " + WaitForDeadlockDetector.detectDeadlockInWaitForGraph(dbWaits));

        long[] jvmDeadlockIds = WaitForDeadlockDetector.reproduceAndDetectJvmDeadlock();
        System.out.println("JVM ThreadMXBean.findDeadlockedThreads() count: " + jvmDeadlockIds.length);
    }
}

