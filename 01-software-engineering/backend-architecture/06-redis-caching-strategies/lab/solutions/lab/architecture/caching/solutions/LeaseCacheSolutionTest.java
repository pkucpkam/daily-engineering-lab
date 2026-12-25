package lab.architecture.caching.solutions;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import lab.architecture.caching.IntegrationTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

/** Lời giải E6: lease — vá khe hở của "update DB rồi xóa cache" khi dữ liệu KHÔNG có cột version. */
class LeaseCacheSolutionTest extends IntegrationTestBase {

    /**
     * Reader bị miss phải xin lease trước khi đọc DB. Writer xóa cả value lẫn lease.
     * Reader chỉ được ghi cache khi lease của nó còn nguyên, nghĩa là chưa có lần ghi nào chen vào.
     */
    static final class LeaseCache {
        private static final Duration LEASE_TTL = Duration.ofSeconds(10);
        private static final RedisScript<Long> SET_IF_LEASE_HELD = RedisScript.of("""
                if redis.call('GET', KEYS[2]) ~= ARGV[2] then
                    return 0
                end
                redis.call('SET', KEYS[1], ARGV[1], 'PX', ARGV[3])
                redis.call('DEL', KEYS[2])
                return 1
                """, Long.class);

        private final StringRedisTemplate redis;

        LeaseCache(StringRedisTemplate redis) {
            this.redis = redis;
        }

        String acquireLease(String key) {
            String token = UUID.randomUUID().toString();
            redis.opsForValue().set(leaseKey(key), token, LEASE_TTL); // lease mới nhất thắng
            return token;
        }

        boolean putWithLease(String key, String value, String token, Duration ttl) {
            Long written = redis.execute(SET_IF_LEASE_HELD, List.of(key, leaseKey(key)),
                    value, token, Long.toString(ttl.toMillis()));
            return written != null && written == 1;
        }

        void invalidate(String key) {
            redis.delete(List.of(key, leaseKey(key))); // một lệnh DEL nhiều key: nguyên tử
        }

        private static String leaseKey(String key) {
            return key + ":lease";
        }
    }

    private static final Duration TTL = Duration.ofSeconds(60);
    private LeaseCache leaseCache;

    @BeforeEach
    void createCache() {
        leaseCache = new LeaseCache(redis);
    }

    @Test
    void undisturbedReaderFillsCache() {
        String token = leaseCache.acquireLease("p:1");

        assertThat(leaseCache.putWithLease("p:1", "v1", token, TTL)).isTrue();
        assertThat(redis.opsForValue().get("p:1")).isEqualTo("v1");
        assertThat(redis.hasKey("p:1:lease")).isFalse();
    }

    @Test
    void slowReaderIsRejectedAfterInvalidation() {
        String token = leaseCache.acquireLease("p:2");      // R miss, đọc DB được "cũ" rồi bị dừng
        leaseCache.invalidate("p:2");                       // W đã commit "mới", xóa cache

        assertThat(leaseCache.putWithLease("p:2", "cũ", token, TTL)).isFalse();
        assertThat(redis.hasKey("p:2")).isFalse();
    }

    @Test
    void readerStartedAfterInvalidationWinsOverOlderReader() {
        String oldToken = leaseCache.acquireLease("p:3");
        leaseCache.invalidate("p:3");
        String newToken = leaseCache.acquireLease("p:3");

        assertThat(leaseCache.putWithLease("p:3", "cũ", oldToken, TTL)).isFalse();
        assertThat(leaseCache.putWithLease("p:3", "mới", newToken, TTL)).isTrue();
        assertThat(redis.opsForValue().get("p:3")).isEqualTo("mới");
    }
}
