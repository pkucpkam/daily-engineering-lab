import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** Job tính lãi hằng đêm. Bảng contract được mô phỏng bằng TreeMap; câu SQL tương ứng ghi ở comment. */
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
        for (int page = 0; ; page++) {
            List<Integer> ids = findPending(page * PAGE_SIZE, PAGE_SIZE);
            if (ids.isEmpty()) return processed;
            System.out.printf("  page %d: ids %d..%d (%d)%n", page, ids.getFirst(), ids.getLast(), ids.size());
            for (int id : ids) {
                addInterest(id);
                contracts.put(id, "DONE"); // UPDATE contract SET status = 'DONE' WHERE id = ?
                processed++;
            }
        }
    }

    // SELECT id FROM contract WHERE status = 'PENDING' ORDER BY id LIMIT ? OFFSET ?
    static List<Integer> findPending(int offset, int limit) {
        return new ArrayList<>(contracts.entrySet().stream()
                .filter(entry -> entry.getValue().equals("PENDING"))
                .skip(offset).limit(limit).map(entry -> entry.getKey()).toList());
    }

    static void addInterest(int id) { /* ghi bút toán lãi */ }

    static long countPending() {
        return contracts.values().stream().filter("PENDING"::equals).count();
    }
}
