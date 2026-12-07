package lab.dsa.graph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mô phỏng cách build tool (Maven Reactor / Gradle) sắp xếp thứ tự biên dịch module
 * bằng thuật toán Kahn (Topological Sort theo bậc vào inDegree) và phát hiện circular dependency.
 */
public final class ModuleBuildPlanner {

    public record BuildPlan(
            boolean success,
            List<String> linearOrder,
            List<List<String>> parallelWaves,
            List<String> cycleIfFailed) {
    }

    private ModuleBuildPlanner() {
    }

    /**
     * @param moduleDependencies map {@code module -> danh sách các module mà nó phụ thuộc vào}
     *                           (tức là mỗi dependency {@code dep} phải build TRƯỚC {@code module}: cạnh {@code dep -> module}).
     */
    public static BuildPlan planBuild(Map<String, List<String>> moduleDependencies) {
        DirectedGraph graph = new DirectedGraph();
        Map<String, Integer> inDegree = new LinkedHashMap<>();

        for (var entry : moduleDependencies.entrySet()) {
            String module = entry.getKey();
            graph.addVertex(module);
            inDegree.putIfAbsent(module, 0);
            for (String dep : entry.getValue()) {
                // Cạnh dep -> module: dep phải build trước module
                graph.addEdge(dep, module);
                inDegree.putIfAbsent(dep, 0);
                inDegree.merge(module, 1, Integer::sum);
            }
        }

        Deque<String> queue = new ArrayDeque<>();
        for (var entry : inDegree.entrySet()) {
            if (entry.getValue() == 0) {
                queue.offer(entry.getKey());
            }
        }

        List<String> linearOrder = new ArrayList<>();
        List<List<String>> waves = new ArrayList<>();

        while (!queue.isEmpty()) {
            int waveSize = queue.size();
            List<String> wave = new ArrayList<>(waveSize);
            for (int i = 0; i < waveSize; i++) {
                String built = queue.poll();
                wave.add(built);
                linearOrder.add(built);
                for (String dependent : graph.neighbors(built)) {
                    int remaining = inDegree.merge(dependent, -1, Integer::sum);
                    if (remaining == 0) {
                        queue.offer(dependent);
                    }
                }
            }
            waves.add(wave);
        }

        if (linearOrder.size() < graph.vertices().size()) {
            List<String> cycle = graph.findDirectedCycle();
            return new BuildPlan(false, List.of(), List.of(), cycle);
        }
        return new BuildPlan(true, linearOrder, waves, List.of());
    }
}

