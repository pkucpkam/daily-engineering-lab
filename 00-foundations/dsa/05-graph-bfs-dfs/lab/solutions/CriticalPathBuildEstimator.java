package lab.dsa.graph.solutions;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lời giải tham khảo E7/E8: Tính Critical Path (thời gian build tối thiểu ngay cả khi chạy
 * song song vô hạn thread) trên DAG các module bằng Topological Sort.
 */
public final class CriticalPathBuildEstimator {

    public record ModuleSpec(String name, int buildSeconds, List<String> dependencies) {
    }

    public record CriticalPathReport(int minParallelBuildSeconds, List<String> bottleneckChain) {
    }

    public static CriticalPathReport estimate(List<ModuleSpec> specs) {
        Map<String, Integer> duration = new HashMap<>();
        Map<String, List<String>> adj = new LinkedHashMap<>();
        Map<String, Integer> inDegree = new LinkedHashMap<>();

        for (ModuleSpec s : specs) {
            duration.put(s.name(), s.buildSeconds());
            adj.putIfAbsent(s.name(), new ArrayList<>());
            inDegree.putIfAbsent(s.name(), 0);
            for (String dep : s.dependencies()) {
                adj.computeIfAbsent(dep, ignored -> new ArrayList<>()).add(s.name());
                inDegree.putIfAbsent(dep, 0);
                inDegree.merge(s.name(), 1, Integer::sum);
            }
        }

        Map<String, Integer> earliestFinish = new HashMap<>();
        Map<String, String> prevOnCritical = new HashMap<>();
        Deque<String> queue = new ArrayDeque<>();

        for (var e : inDegree.entrySet()) {
            String m = e.getKey();
            earliestFinish.put(m, duration.getOrDefault(m, 0));
            if (e.getValue() == 0) {
                queue.offer(m);
            }
        }

        int processed = 0;
        String globalLast = null;
        int maxFinish = 0;

        while (!queue.isEmpty()) {
            String u = queue.poll();
            processed++;
            int finishU = earliestFinish.get(u);
            if (finishU > maxFinish) {
                maxFinish = finishU;
                globalLast = u;
            }
            for (String v : adj.getOrDefault(u, List.of())) {
                int candidateFinish = finishU + duration.getOrDefault(v, 0);
                if (candidateFinish > earliestFinish.get(v)) {
                    earliestFinish.put(v, candidateFinish);
                    prevOnCritical.put(v, u);
                }
                if (inDegree.merge(v, -1, Integer::sum) == 0) {
                    queue.offer(v);
                }
            }
        }

        if (processed < adj.size()) {
            throw new IllegalStateException("Circular dependency exists; cannot compute critical path.");
        }

        List<String> chain = new ArrayList<>();
        for (String cur = globalLast; cur != null; cur = prevOnCritical.get(cur)) {
            chain.add(cur);
        }
        java.util.Collections.reverse(chain);
        return new CriticalPathReport(maxFinish, chain);
    }

    public static void main(String[] args) {
        var specs = List.of(
                new ModuleSpec("common-model", 5, List.of()),
                new ModuleSpec("common-security", 12, List.of("common-model")),
                new ModuleSpec("db-migration", 4, List.of("common-model")),
                new ModuleSpec("inventory", 18, List.of("common-model", "db-migration")),
                new ModuleSpec("payment", 10, List.of("common-model", "common-security")),
                new ModuleSpec("order-service", 15, List.of("inventory", "payment")),
                new ModuleSpec("api-gateway", 6, List.of("common-security", "order-service"))
        );
        var report = estimate(specs);
        System.out.println("Min parallel build time = " + report.minParallelBuildSeconds() + "s | Critical path: " + report.bottleneckChain());
    }
}

