package lab.architecture.caching.solutions;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import lab.architecture.caching.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Lời giải E7: mỗi lô có batch id; DB ghi nhận batch id trong CÙNG transaction với dữ liệu. */
class IdempotentFlushSolutionTest extends IntegrationTestBase {

    static final class IdempotentViewFlusher {
        private static final String PENDING = "views2:pending";
        private static final String FLUSHING = "views2:flushing";
        private static final String BATCH_ID = "batchId";

        /** Đổi tên và gắn batch id trong một script: không bao giờ có lô dở dang mà thiếu id. */
        private static final RedisScript<Long> TAKE_BATCH = RedisScript.of("""
                if redis.call('EXISTS', KEYS[2]) == 1 then return 1 end
                if redis.call('EXISTS', KEYS[1]) == 0 then return 0 end
                redis.call('RENAME', KEYS[1], KEYS[2])
                redis.call('HSET', KEYS[2], ARGV[1], ARGV[2])
                return 1
                """, Long.class);

        private final StringRedisTemplate redis;
        private final JdbcTemplate jdbc;
        private final TransactionTemplate tx;

        IdempotentViewFlusher(StringRedisTemplate redis, JdbcTemplate jdbc, TransactionTemplate tx) {
            this.redis = redis;
            this.jdbc = jdbc;
            this.tx = tx;
        }

        void recordView(long productId) {
            redis.opsForHash().increment(PENDING, Long.toString(productId), 1);
        }

        void flush() {
            Map<String, String> batch = takeBatch();
            if (!batch.isEmpty()) {
                applyOnce(batch);
                redis.delete(FLUSHING);
            }
        }

        Map<String, String> takeBatch() {
            redis.execute(TAKE_BATCH, List.of(PENDING, FLUSHING), BATCH_ID, UUID.randomUUID().toString());
            return redis.<String, String>opsForHash().entries(FLUSHING);
        }

        void applyOnce(Map<String, String> batch) {
            tx.executeWithoutResult(status -> {
                int inserted = jdbc.update("INSERT INTO view_flush(batch_id) VALUES (?) ON CONFLICT DO NOTHING",
                        batch.get(BATCH_ID));
                if (inserted == 0) {
                    return; // lô này đã commit ở lần chạy trước khi tiến trình chết
                }
                List<Object[]> rows = batch.entrySet().stream()
                        .filter(e -> !e.getKey().equals(BATCH_ID))
                        .map(e -> new Object[] {Long.parseLong(e.getValue()), Long.parseLong(e.getKey())})
                        .toList();
                jdbc.batchUpdate("UPDATE product SET views = views + ? WHERE id = ?", rows);
            });
        }
    }

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TransactionTemplate tx;
    private IdempotentViewFlusher flusher;

    @BeforeEach
    void setUp() {
        jdbc.execute("CREATE TABLE IF NOT EXISTS view_flush (batch_id text PRIMARY KEY, applied_at timestamptz DEFAULT now())");
        jdbc.update("UPDATE product SET views = 0");
        flusher = new IdempotentViewFlusher(redis, jdbc, tx);
    }

    @Test
    void crashAfterDatabaseCommitDoesNotCountTwice() {
        IntStream.range(0, 100).forEach(i -> flusher.recordView(1));

        flusher.applyOnce(flusher.takeBatch()); // DB commit xong, chết trước khi xóa lô trên Redis
        flusher.flush();                        // chạy lại đúng lô đó

        assertThat(viewsOf(1)).isEqualTo(100);
    }

    @Test
    void viewsArrivingDuringFlushGoToNextBatch() {
        flusher.recordView(2);
        Map<String, String> batch = flusher.takeBatch();
        flusher.recordView(2);

        flusher.applyOnce(batch);
        flusher.flush();
        flusher.flush();

        assertThat(viewsOf(2)).isEqualTo(2);
    }

    private long viewsOf(long id) {
        return jdbc.queryForObject("SELECT views FROM product WHERE id = ?", Long.class, id);
    }
}
