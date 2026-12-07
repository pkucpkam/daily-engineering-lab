package lab.dsa.graph;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class GraphLabTest {

    @Test
    void kahnTopologicalSortOrdersDependenciesBeforeDependentsAndGroupsWaves() {
        Map<String, List<String>> deps = new LinkedHashMap<>();
        deps.put("core", List.of());
        deps.put("storage", List.of("core"));
        deps.put("auth", List.of("core"));
        deps.put("api", List.of("storage", "auth"));

        var plan = ModuleBuildPlanner.planBuild(deps);
        assertThat(plan.success()).isTrue();
        assertThat(plan.parallelWaves()).containsExactly(
                List.of("core"),
                List.of("storage", "auth"),
                List.of("api")
        );

        List<String> order = plan.linearOrder();
        assertThat(order.indexOf("core")).isLessThan(order.indexOf("storage"));
        assertThat(order.indexOf("core")).isLessThan(order.indexOf("auth"));
        assertThat(order.indexOf("storage")).isLessThan(order.indexOf("api"));
        assertThat(order.indexOf("auth")).isLessThan(order.indexOf("api"));
    }

    @Test
    void diamondDagIsNotMistakenForCycleWhileTrueDirectedCycleIsCaught() {
        // Đồ thị kim cương A -> B, A -> C, B -> D, C -> D là DAG hợp lệ, KHÔNG có chu trình!
        DirectedGraph diamond = new DirectedGraph();
        diamond.addEdge("A", "B");
        diamond.addEdge("A", "C");
        diamond.addEdge("B", "D");
        diamond.addEdge("C", "D");
        assertThat(diamond.findDirectedCycle()).isEmpty();
        assertThat(diamond.shortestPathBfs("A", "D")).hasSize(3);

        // Chu trình thật: auth -> api -> billing -> auth
        Map<String, List<String>> cyclic = new LinkedHashMap<>();
        cyclic.put("auth", List.of("billing"));
        cyclic.put("api", List.of("auth"));
        cyclic.put("billing", List.of("api"));

        var plan = ModuleBuildPlanner.planBuild(cyclic);
        assertThat(plan.success()).isFalse();
        assertThat(plan.cycleIfFailed().size()).isGreaterThanOrEqualTo(4);
        assertThat(plan.cycleIfFailed().getFirst()).isEqualTo(plan.cycleIfFailed().getLast());
    }

    @Test
    void waitForGraphAndJvmThreadMxBeanDetectDeadlocksAccurately() throws Exception {
        var waitsNoCycle = List.of(
                new WaitForDeadlockDetector.LockWait("TX-1", "TX-2"),
                new WaitForDeadlockDetector.LockWait("TX-2", "TX-3")
        );
        assertThat(WaitForDeadlockDetector.detectDeadlockInWaitForGraph(waitsNoCycle)).isEmpty();

        var waitsCycle = List.of(
                new WaitForDeadlockDetector.LockWait("TX-1", "TX-2"),
                new WaitForDeadlockDetector.LockWait("TX-2", "TX-3"),
                new WaitForDeadlockDetector.LockWait("TX-3", "TX-1")
        );
        List<String> cycle = WaitForDeadlockDetector.detectDeadlockInWaitForGraph(waitsCycle);
        assertThat(cycle).containsExactly("TX-1", "TX-2", "TX-3", "TX-1");

        long[] deadlockedThreads = WaitForDeadlockDetector.reproduceAndDetectJvmDeadlock();
        assertThat(deadlockedThreads).hasSize(2);
    }
}

