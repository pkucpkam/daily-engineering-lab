package lab.dsa.graph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Đồ thị có hướng biểu diễn bằng Adjacency List: tốn O(V + E) bộ nhớ
 * (tối ưu cho đồ thị thưa như module dependency hay wait-for graph thay vì ma trận O(V^2)).
 *
 * <p>Hỗ trợ BFS shortest path (số hop) và phát hiện chu trình có hướng bằng DFS 3 màu:
 * UNVISITED (0 / Trắng), VISITING (1 / Xám - đang nằm trên call stack), VISITED (2 / Đen).
 */
public final class DirectedGraph {

    private enum Color {
        UNVISITED, VISITING, VISITED
    }

    private final Map<String, Set<String>> adj = new LinkedHashMap<>();

    public void addVertex(String v) {
        adj.computeIfAbsent(v, ignored -> new LinkedHashSet<>());
    }

    public void addEdge(String from, String to) {
        addVertex(from);
        addVertex(to);
        adj.get(from).add(to);
    }

    public Set<String> vertices() {
        return Collections.unmodifiableSet(adj.keySet());
    }

    public Set<String> neighbors(String v) {
        return adj.getOrDefault(v, Set.of());
    }

    /**
     * BFS tìm đường đi ngắn nhất theo số cạnh từ {@code start} tới {@code target}.
     */
    public List<String> shortestPathBfs(String start, String target) {
        if (!adj.containsKey(start) || !adj.containsKey(target)) {
            return List.of();
        }
        if (start.equals(target)) {
            return List.of(start);
        }

        Map<String, String> parent = new HashMap<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.offer(start);
        parent.put(start, null);

        while (!queue.isEmpty()) {
            String cur = queue.poll();
            for (String next : neighbors(cur)) {
                if (!parent.containsKey(next)) {
                    parent.put(next, cur);
                    if (next.equals(target)) {
                        return reconstructPath(parent, target);
                    }
                    queue.offer(next);
                }
            }
        }
        return List.of();
    }

    private List<String> reconstructPath(Map<String, String> parent, String target) {
        List<String> path = new ArrayList<>();
        for (String cur = target; cur != null; cur = parent.get(cur)) {
            path.add(cur);
        }
        Collections.reverse(path);
        return path;
    }

    /**
     * Phát hiện chu trình trên đồ thị có hướng bằng DFS 3 màu (WHITE/GRAY/BLACK).
     * Lưu ý: Không thể dùng 1 tập visited boolean đơn thuần vì cấu trúc kim cương (A->B, A->C, B->D, C->D)
     * sẽ chạm D hai lần nhưng KHÔNG phải chu trình; chỉ khi gặp lại đỉnh đang VISITING (Xám) mới là cycle!
     */
    public List<String> findDirectedCycle() {
        Map<String, Color> colors = new HashMap<>();
        Map<String, String> parent = new HashMap<>();
        for (String v : adj.keySet()) {
            colors.put(v, Color.UNVISITED);
        }

        for (String v : adj.keySet()) {
            if (colors.get(v) == Color.UNVISITED) {
                List<String> cycle = dfsCycle(v, colors, parent);
                if (!cycle.isEmpty()) {
                    return cycle;
                }
            }
        }
        return List.of();
    }

    private List<String> dfsCycle(String u, Map<String, Color> colors, Map<String, String> parent) {
        colors.put(u, Color.VISITING);
        for (String v : neighbors(u)) {
            Color c = colors.get(v);
            if (c == Color.VISITING) {
                return extractCycle(u, v, parent);
            }
            if (c == Color.UNVISITED) {
                parent.put(v, u);
                List<String> found = dfsCycle(v, colors, parent);
                if (!found.isEmpty()) {
                    return found;
                }
            }
        }
        colors.put(u, Color.VISITED);
        return List.of();
    }

    private List<String> extractCycle(String current, String cycleStart, Map<String, String> parent) {
        List<String> cycle = new ArrayList<>();
        cycle.add(cycleStart);
        for (String p = current; p != null && !p.equals(cycleStart); p = parent.get(p)) {
            cycle.add(p);
        }
        cycle.add(cycleStart);
        Collections.reverse(cycle);
        return cycle;
    }
}

