import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** Bản sửa: lật trang bằng khóa, và tự đối soát trước khi báo thành công. Bảng contract được mô phỏng bằng TreeMap; câu SQL tương ứng ghi ở comment. */
public class InterestJob {
    static final int PAGE_SIZE = 100;
    static final TreeMap<Integer, String> contracts = new TreeMap<>();

    public static void main(String[] args) {
        for (int id = 1; id <= 1_000; id++) contracts.put(id, "PENDING");
        for (int night = 1; night <= 4; night++) {
            System.out.printf("night %d: job started, status=PENDING count=%d%n", night, countPending());
            int processed = run();
            System.out.printf("night %d: job COMPLETED processed=%d errors=0%n", night, processed);
        }
        System.out.println("still PENDING: " + countPending());
    }

    static int run() {
        int processed = 0;
        int lastId = 0;
        long expected = countPending();
        for (int page = 0; ; page++) {
            List<Integer> ids = findPendingAfter(lastId, PAGE_SIZE);
            if (ids.isEmpty()) {
                // So với số đếm TRƯỚC khi chạy, không so với chính bộ đếm của vòng lặp.
                if (processed != expected || countPending() != 0) {
                    throw new IllegalStateException("đối soát lệch: expected=" + expected + " processed=" + processed);
                }
                return processed;
            }
            System.out.printf("  page %d: ids %d..%d (%d)%n", page, ids.getFirst(), ids.getLast(), ids.size());
            for (int id : ids) {
                addInterest(id);
                contracts.put(id, "DONE"); // UPDATE contract SET status = 'DONE' WHERE id = ?
                processed++;
            }
            lastId = ids.getLast();
        }
    }

    // SELECT id FROM contract WHERE status = 'PENDING' AND id > ? ORDER BY id LIMIT ?
    static List<Integer> findPendingAfter(int lastId, int limit) {
        return new ArrayList<>(contracts.tailMap(lastId, false).entrySet().stream()
                .filter(entry -> entry.getValue().equals("PENDING"))
                .limit(limit).map(entry -> entry.getKey()).toList());
    }

    static void addInterest(int id) { /* ghi bút toán lãi */ }

    static long countPending() {
        return contracts.values().stream().filter("PENDING"::equals).count();
    }
}
