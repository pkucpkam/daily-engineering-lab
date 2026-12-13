package lab.architecture.restapi;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Lưu kết quả theo Idempotency-Key. Production: bảng DB (unique key) hoặc Redis với TTL 24h, lưu CÙNG transaction
 * với dữ liệu nghiệp vụ nếu có thể. Ở đây in-memory để tập trung vào giao thức.
 */
public class IdempotencyStore {

    public enum State { IN_PROGRESS, DONE }

    public record Entry(String requestHash, State state, int status, Object body, String location) {
    }

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();

    /** null nếu key mới (và đã giành được quyền xử lý); ngược lại trả entry hiện có. Atomic nhờ putIfAbsent. */
    public Entry begin(String key, String requestHash) {
        return entries.putIfAbsent(key, new Entry(requestHash, State.IN_PROGRESS, 0, null, null));
    }

    public void complete(String key, String requestHash, int status, Object body, String location) {
        entries.put(key, new Entry(requestHash, State.DONE, status, body, location));
    }

    /** Xử lý thất bại (lỗi hệ thống) → xóa để client retry được với cùng key. */
    public void abandon(String key) {
        entries.remove(key);
    }
}
