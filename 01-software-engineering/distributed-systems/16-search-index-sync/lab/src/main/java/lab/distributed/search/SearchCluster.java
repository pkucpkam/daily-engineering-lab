package lab.distributed.search;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Mô phỏng phần của Elasticsearch mà bài học cần: index, alias và version_type=external.
 * Không mô phỏng phân tích từ, chấm điểm hay refresh.
 */
public final class SearchCluster {
    public record Document(String name, long version, boolean deleted) {}

    private final Map<String, Map<Long, Document>> indexes = new HashMap<>();
    private final Map<String, String> aliases = new HashMap<>();

    public void createIndex(String index) {
        indexes.put(index, new HashMap<>());
    }

    public void pointAlias(String alias, String index) {
        aliases.put(alias, index);
    }

    /** Ai tới sau thắng, bất kể dữ liệu cũ hay mới. */
    public void putWithoutVersion(String index, long id, String name) {
        documents(index).put(id, new Document(name, 0, false));
    }

    /** Chỉ nhận phiên bản mới hơn. Trả về false tương ứng HTTP 409, và 409 ở đây là chuyện bình thường. */
    public boolean put(String index, long id, String name, long version) {
        return write(index, id, new Document(name, version, false));
    }

    /** Giữ lại dấu vết đã xóa, nếu không một sự kiện cũ tới muộn sẽ làm tài liệu sống lại. */
    public boolean delete(String index, long id, long version) {
        return write(index, id, new Document("", version, true));
    }

    public List<String> search(String aliasOrIndex, String word) {
        List<String> found = new ArrayList<>();
        for (Document document : documents(aliasOrIndex).values()) {
            if (!document.deleted() && document.name().contains(word)) {
                found.add(document.name());
            }
        }
        return found;
    }

    private boolean write(String index, long id, Document next) {
        Document current = documents(index).get(id);
        if (current != null && current.version() >= next.version()) {
            return false;
        }
        documents(index).put(id, next);
        return true;
    }

    private Map<Long, Document> documents(String aliasOrIndex) {
        return indexes.get(aliases.getOrDefault(aliasOrIndex, aliasOrIndex));
    }
}
