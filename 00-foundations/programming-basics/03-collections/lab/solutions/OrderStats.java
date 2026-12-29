import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Điền các chỗ TODO rồi chạy lại: java OrderStats.java */
public class OrderStats {
    record Order(int id, String customer, String city, long total) {}

    static final List<Order> ORDERS = List.of(
            new Order(1, "An", "Hà Nội", 300_000),
            new Order(2, "Bình", "Đà Nẵng", 150_000),
            new Order(3, "An", "Hà Nội", 200_000),
            new Order(4, "Chi", "Hà Nội", 900_000),
            new Order(5, "Bình", "Đà Nẵng", 50_000));

    /** Khách khác nhau, không lặp. */
    static Set<String> customers(List<Order> orders) {
        Set<String> names = new HashSet<>();
        for (Order order : orders) {
            names.add(order.customer());
        }
        return names;
    }

    /** Tổng tiền theo thành phố. */
    static Map<String, Long> totalByCity(List<Order> orders) {
        Map<String, Long> totals = new HashMap<>();
        for (Order order : orders) {
            totals.merge(order.city(), order.total(), Long::sum);
        }
        return totals;
    }

    /** Id các đơn từ minimum trở lên, đắt nhất trước. Viết bằng stream. */
    static List<Integer> bigOrders(List<Order> orders, long minimum) {
        return orders.stream()
                .filter(order -> order.total() >= minimum)
                .sorted((a, b) -> Long.compare(b.total(), a.total()))
                .map(Order::id)
                .toList();
    }

    /** Bỏ đơn dưới minimum, giữ nguyên danh sách gốc. */
    static List<Order> withoutSmall(List<Order> orders, long minimum) {
        return orders.stream().filter(order -> order.total() >= minimum).toList();
    }

    public static void main(String[] args) {
        check("customers", customers(ORDERS), Set.of("An", "Bình", "Chi"));
        check("totalByCity", new TreeMap<>(totalByCity(ORDERS)).toString(), "{Hà Nội=1400000, Đà Nẵng=200000}");
        check("bigOrders từ 200.000", bigOrders(ORDERS, 200_000), List.of(4, 1, 3));
        check("bigOrders khi không có đơn nào", bigOrders(List.of(), 1), List.of());
        check("withoutSmall", withoutSmall(ORDERS, 200_000).size(), 3);
        check("danh sách gốc còn nguyên", ORDERS.size(), 5);
        System.out.println(passed + "/" + total);
    }

    static int passed;
    static int total;

    /** So kết quả của bạn với kết quả đúng. Không cần hiểu hàm này trong buổi đầu. */
    static void check(String name, Object actual, Object expected) {
        total++;
        boolean ok = java.util.Objects.equals(actual, expected);
        if (ok) passed++;
        System.out.println((ok ? "OK    " : "SAI   ") + name + (ok ? "" : "  -> bạn ra " + actual + ", đúng là " + expected));
    }
}
