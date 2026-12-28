package lab.architecture.batch;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Hai cách lật trang trên một tập dữ liệu bị chính job làm nhỏ dần. */
@Component
public class PendingContractReader {
    private final JdbcTemplate jdbc;

    public PendingContractReader(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** SAI: mỗi trang xử lý xong thì rời khỏi tập PENDING, nên OFFSET nhảy qua đúng một trang chưa làm. */
    public int processWithOffset(int pageSize) {
        int processed = 0;
        for (int page = 0; ; page++) {
            List<Long> ids = jdbc.queryForList(
                    "SELECT id FROM contract WHERE status = 'PENDING' ORDER BY id LIMIT ? OFFSET ?",
                    Long.class, pageSize, page * pageSize);
            if (ids.isEmpty()) return processed;
            processed += markDone(ids);
        }
    }

    /** ĐÚNG: nhớ khóa cuối cùng đã đọc, không đếm vị trí. */
    public int processWithKeyset(int pageSize) {
        int processed = 0;
        long lastId = 0;
        while (true) {
            List<Long> ids = jdbc.queryForList(
                    "SELECT id FROM contract WHERE status = 'PENDING' AND id > ? ORDER BY id LIMIT ?",
                    Long.class, lastId, pageSize);
            if (ids.isEmpty()) return processed;
            processed += markDone(ids);
            lastId = ids.getLast();
        }
    }

    private int markDone(List<Long> ids) {
        jdbc.batchUpdate("UPDATE contract SET status = 'DONE' WHERE id = ?",
                ids.stream().map(id -> new Object[] {id}).toList());
        return ids.size();
    }
}
