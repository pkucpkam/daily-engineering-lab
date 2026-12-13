package lab.architecture.restapi;

import java.util.ArrayList;
import java.util.List;

/**
 * So sánh offset vs cursor khi dữ liệu thay đổi giữa hai lần lấy trang, và chi phí "đọc rồi bỏ" của offset.
 *   mvn -q compile exec:java
 */
public final class PaginationDemo {

    public static void main(String[] args) {
        OrderStore store = new OrderStore();
        for (int i = 1; i <= 5; i++) store.create(new CreateOrderRequest("c-" + i, 1000, null));

        List<Order> offsetP1 = store.pageByOffset(0, 2);
        List<Order> cursorP1 = store.pageAfter(null, null, 2);
        Order last = cursorP1.get(cursorP1.size() - 1);

        store.create(new CreateOrderRequest("new", 1000, null));       // đơn mới chen lên đầu

        List<Order> offsetP2 = store.pageByOffset(2, 2);
        List<Order> cursorP2 = store.pageAfter(last.createdAt(), last.id(), 2);

        System.out.println("== 5 đơn, trang 2 phần tử, mới nhất trước; giữa trang 1 và 2 có 1 đơn mới");
        System.out.println("offset : trang1=" + ids(offsetP1) + "  trang2=" + ids(offsetP2) + "  ← " + dupNote(offsetP1, offsetP2));
        System.out.println("cursor : trang1=" + ids(cursorP1) + "  trang2=" + ids(cursorP2) + "  ← " + dupNote(cursorP1, cursorP2));
        System.out.println("cursor trang 2 = " + OrdersController.encodeCursor(last) + "  (opaque với client)");

        System.out.println();
        System.out.println("== Chi phí offset: số phần tử phải duyệt để lấy trang ở offset N (limit 20), 200.000 đơn");
        OrderStore big = new OrderStore();
        for (int i = 0; i < 200_000; i++) big.create(new CreateOrderRequest("c", 1000, null));
        for (int offset : new int[]{0, 1_000, 10_000, 100_000, 190_000}) {
            long t0 = System.nanoTime();
            for (int r = 0; r < 20; r++) big.pageByOffset(offset, 20);
            long offUs = (System.nanoTime() - t0) / 20 / 1_000;
            Order anchor = big.pageByOffset(offset == 0 ? 0 : offset - 1, 1).get(0);
            t0 = System.nanoTime();
            for (int r = 0; r < 20; r++) big.pageAfter(anchor.createdAt(), anchor.id(), 20);
            long curUs = (System.nanoTime() - t0) / 20 / 1_000;
            System.out.printf("offset=%,7d   offset: %,6d µs/trang   cursor: %,4d µs/trang%n", offset, offUs, curUs);
        }
    }

    private static List<String> ids(List<Order> l) {
        return l.stream().map(Order::id).toList();
    }

    private static String dupNote(List<Order> a, List<Order> b) {
        List<String> all = new ArrayList<>(ids(a));
        all.addAll(ids(b));
        long dup = all.size() - all.stream().distinct().count();
        return dup == 0 ? "không trùng" : dup + " phần tử bị TRÙNG";
    }
}
