package lab.architecture.caching;

import java.util.List;
import java.util.Map;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Write-behind: ghi vào Redis rồi trả lời ngay, gom lô đẩy xuống DB sau.
 * Chỉ hợp với dữ liệu chấp nhận mất vài giây cuối (lượt xem), không hợp với tiền.
 */
@Component
public class ViewCounter {
    public static final String PENDING = "views:pending";
    public static final String FLUSHING = "views:flushing";

    private final StringRedisTemplate redis;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    ViewCounter(StringRedisTemplate redis, JdbcTemplate jdbc, TransactionTemplate tx) {
        this.redis = redis;
        this.jdbc = jdbc;
        this.tx = tx;
    }

    public void recordView(long productId) {
        redis.opsForHash().increment(PENDING, Long.toString(productId), 1);
    }

    /** Trả về số dòng UPDATE đã gửi xuống DB. Giả định chỉ một instance chạy flush. */
    public int flush() {
        Map<Object, Object> batch = takeBatch();
        if (batch.isEmpty()) {
            return 0;
        }
        applyToDatabase(batch);
        acknowledge();
        return batch.size();
    }

    /** RENAME là nguyên tử: view đến sau rơi vào hash PENDING mới, không lẫn vào lô đang đẩy. */
    public Map<Object, Object> takeBatch() {
        boolean unfinishedBatch = Boolean.TRUE.equals(redis.hasKey(FLUSHING));
        if (!unfinishedBatch) {
            if (!Boolean.TRUE.equals(redis.hasKey(PENDING))) {
                return Map.of();
            }
            redis.rename(PENDING, FLUSHING);
        }
        return redis.opsForHash().entries(FLUSHING);
    }

    /** ⚠️ Chết giữa hàm này và {@link #acknowledge()} thì lô được cộng HAI lần khi chạy lại (bài E7). */
    public void applyToDatabase(Map<Object, Object> batch) {
        List<Object[]> rows = batch.entrySet().stream()
                .map(e -> new Object[] {Long.parseLong((String) e.getValue()), Long.parseLong((String) e.getKey())})
                .toList();
        tx.executeWithoutResult(status ->
                jdbc.batchUpdate("UPDATE product SET views = views + ? WHERE id = ?", rows));
    }

    public void acknowledge() {
        redis.delete(FLUSHING);
    }
}
