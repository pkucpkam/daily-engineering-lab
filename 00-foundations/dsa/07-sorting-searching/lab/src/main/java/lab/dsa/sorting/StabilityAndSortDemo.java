package lab.dsa.sorting;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Minh họa sự khác biệt giữa:
 * - TimSort (Collections.sort / List.sort / Arrays.sort(Object[])): STABLE, thích nghi cực nhanh O(N) khi dữ liệu gần sorted
 * - Dual-Pivot Quicksort (Arrays.sort(int[])): UNSTABLE (vô nghĩa với primitive), in-place nhanh trên dữ liệu ngẫu nhiên.
 */
public final class StabilityAndSortDemo {

    public record TaskItem(int id, String priority, int createdOrder) {
    }

    public record SortBenchmarkReport(
            long randomPrimitivesMs,
            long randomObjectsTimSortMs,
            long nearlySortedPrimitivesMs,
            long nearlySortedObjectsTimSortMs) {
    }

    private StabilityAndSortDemo() {
    }

    /**
     * Chứng minh tính Stable của TimSort (Collections.sort / List.sort):
     * Sắp xếp lần 1 theo createdOrder tăng dần, sau đó sort lần 2 chỉ theo priority ("HIGH" < "LOW").
     * Những task có cùng priority PHẢI giữ nguyên thứ tự createdOrder ban đầu!
     */
    public static List<TaskItem> sortByPriorityPreservingCreationOrder(List<TaskItem> items) {
        List<TaskItem> copy = new ArrayList<>(items);
        copy.sort(Comparator.comparing(TaskItem::priority)); // TimSort (stable)
        return copy;
    }

    public static SortBenchmarkReport benchmarkDualPivotVsTimSort(int size) {
        Random rnd = new Random(42);
        int[] randPrim = new int[size];
        Integer[] randObj = new Integer[size];
        for (int i = 0; i < size; i++) {
            int v = rnd.nextInt();
            randPrim[i] = v;
            randObj[i] = v;
        }

        int[] nearSortedPrim = new int[size];
        Integer[] nearSortedObj = new Integer[size];
        for (int i = 0; i < size; i++) {
            int v = (i % 10_000 == 0) ? size - i : i; // 99.99% đã có thứ tự sẵn
            nearSortedPrim[i] = v;
            nearSortedObj[i] = v;
        }

        long t0 = System.nanoTime();
        Arrays.sort(randPrim);
        long randPrimMs = (System.nanoTime() - t0) / 1_000_000;

        t0 = System.nanoTime();
        Arrays.sort(randObj);
        long randObjMs = (System.nanoTime() - t0) / 1_000_000;

        t0 = System.nanoTime();
        Arrays.sort(nearSortedPrim);
        long nearPrimMs = (System.nanoTime() - t0) / 1_000_000;

        t0 = System.nanoTime();
        Arrays.sort(nearSortedObj);
        long nearObjMs = (System.nanoTime() - t0) / 1_000_000;

        return new SortBenchmarkReport(randPrimMs, randObjMs, nearPrimMs, nearObjMs);
    }
}

