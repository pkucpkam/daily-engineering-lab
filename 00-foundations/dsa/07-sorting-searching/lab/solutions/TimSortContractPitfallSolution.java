package lab.dsa.sorting.solutions;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Lời giải tham khảo E7/E8:
 * 1) Minh họa lỗi "Comparison method violates its general contract" trong TimSort (JDK 7+)
 *    khi Comparator dùng phép trừ bị tràn số hoặc thiếu tính bắc cầu.
 * 2) Cách viết Comparator đúng chuẩn (Integer.compare / Comparator.comparingInt).
 */
public final class TimSortContractPitfallSolution {

    public static void main(String[] args) {
        Integer[] values = new Integer[128];
        for (int i = 0; i < values.length; i++) {
            // Chứa giá trị trùng nhau xen kẽ giá trị lớn để kích hoạt mergeLo/mergeHi của TimSort
            values[i] = (i % 5 == 0) ? 0 : (i % 3);
        }

        // ❌ SAI kinh điển: Quên trả về 0 khi a == b (vi phạm phản xạ & đối xứng: compare(x, x) != 0)
        Comparator<Integer> brokenComparator = (a, b) -> (a > b) ? 1 : -1;
        try {
            Arrays.sort(values.clone(), brokenComparator);
            System.out.println("Unexpectedly did not throw");
        } catch (IllegalArgumentException ex) {
            System.out.println("Caught TimSort contract error: " + ex.getMessage());
        }

        // ✅ ĐÚNG: Dùng Integer.compare(a, b) -> không bao giờ tràn số!
        Integer[] safe = values.clone();
        Arrays.sort(safe, Integer::compare);
        System.out.println("Safe sorted min=" + safe[0] + ", max=" + safe[safe.length - 1]);

        // ✅ ĐÚNG cho Comparator nhiều tầng:
        List<String> items = new ArrayList<>(List.of("b-2", "a-1", "a-10"));
        items.sort(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()));
        System.out.println("Multi-key sorted: " + items);
    }
}
