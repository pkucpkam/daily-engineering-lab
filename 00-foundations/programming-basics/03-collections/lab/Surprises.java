import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

/** Đoán từng dòng trước khi chạy: java Surprises.java */
public class Surprises {
    static class PlainPoint {
        final int x;
        PlainPoint(int x) { this.x = x; }
    }

    record RecordPoint(int x) {}

    public static void main(String[] args) {
        Set<Object> plain = new HashSet<>(Arrays.asList(new PlainPoint(1), new PlainPoint(1)));
        Set<Object> records = new HashSet<>(Arrays.asList(new RecordPoint(1), new RecordPoint(1)));
        System.out.println("1) hai điểm giống nhau trong HashSet: class = " + plain.size() + ", record = " + records.size());

        List<Integer> numbers = new ArrayList<>(List.of(1, 2, 3, 4));
        try {
            for (Integer n : numbers) {
                if (n % 2 == 0) numbers.remove(n);
            }
            System.out.println("2) xóa khi đang duyệt: " + numbers);
        } catch (RuntimeException e) {
            System.out.println("2) xóa khi đang duyệt: " + e.getClass().getSimpleName());
        }

        List<Integer> ids = new ArrayList<>(List.of(10, 20, 30));
        ids.remove(1);
        System.out.println("3) remove(1) trên [10, 20, 30]: " + ids);

        System.out.printf("4) 5.000 lần contains trên 100.000 phần tử: ArrayList %d ms, HashSet %d ms%n",
                lookups(new ArrayList<>(range())), lookups(new HashSet<>(range())));
        System.out.printf("5) 5.000 lần get(giữa): ArrayList %d ms, LinkedList %d ms%n",
                middleReads(new ArrayList<>(range())), middleReads(new LinkedList<>(range())));
    }

    static List<Integer> range() {
        List<Integer> values = new ArrayList<>();
        for (int i = 0; i < 100_000; i++) values.add(i);
        return values;
    }

    static long lookups(java.util.Collection<Integer> values) {
        long started = System.nanoTime();
        int found = 0;
        for (int i = 0; i < 5_000; i++) if (values.contains(95_000 + i)) found++;
        if (found != 5_000) throw new IllegalStateException();
        return (System.nanoTime() - started) / 1_000_000;
    }

    static long middleReads(List<Integer> values) {
        long started = System.nanoTime();
        long sum = 0;
        for (int i = 0; i < 5_000; i++) sum += values.get(50_000);
        if (sum == 0) throw new IllegalStateException();
        return (System.nanoTime() - started) / 1_000_000;
    }
}
