package lab.performance.profiling.solutions;

import lab.performance.profiling.OrderService;
import lab.performance.profiling.PoorMansSampler;
import lab.performance.profiling.ProfilingLabRunner;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lời giải E7 — tính SELF time (frame trên cùng của stack = "đỉnh" flame graph) từ collapsed stacks,
 * rồi so frame self lớn nhất của CPU profile với wall-clock profile.
 */
class SelfTimeSolutionTest {

    /** frame lá → % mẫu mà frame đó nằm trên cùng (self). */
    static Map<String, Double> selfPercent(Map<String, Integer> collapsed) {
        int total = collapsed.values().stream().mapToInt(Integer::intValue).sum();
        Map<String, Double> self = new HashMap<>();
        collapsed.forEach((stack, n) -> {
            String leaf = stack.substring(stack.lastIndexOf(';') + 1);
            self.merge(leaf, 100.0 * n / total, Double::sum);
        });
        return self;
    }

    static List<Map.Entry<String, Double>> top(Map<String, Double> self, int k) {
        return self.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue(Comparator.reverseOrder()))
                .limit(k).toList();
    }

    @Test
    void wallSelfTopIsTheBlockedAuditWhileCpuSelfTopIsElsewhere() throws Exception {
        PoorMansSampler s = ProfilingLabRunner.run(OrderService.Options.SLOW, 3, true).sampler();
        var cpuTop = top(selfPercent(s.stacks(PoorMansSampler.Mode.CPU)), 5);
        var wallTop = top(selfPercent(s.stacks(PoorMansSampler.Mode.WALL)), 5);
        System.out.println("CPU  self top-5: " + cpuTop);
        System.out.println("WALL self top-5: " + wallTop);

        // Wall: thread BLOCKED trên monitor có frame trên cùng chính là OrderService.audit (chờ ở monitorenter)
        assertThat(wallTop.get(0).getKey()).isEqualTo("OrderService.audit");
        assertThat(wallTop.get(0).getValue()).isGreaterThan(50.0);
        // CPU: audit gần như biến mất vì thread BLOCKED không ở trạng thái RUNNABLE. So tương đối chứ không đặt
        // ngưỡng tuyệt đối: profile CPU ở đây chỉ có khoảng 200 mẫu, vài mẫu lẻ đã thành 5–8%.
        assertThat(selfPercent(s.stacks(PoorMansSampler.Mode.CPU)).getOrDefault("OrderService.audit", 0.0))
                .isLessThan(wallTop.get(0).getValue() / 3);
    }
}
