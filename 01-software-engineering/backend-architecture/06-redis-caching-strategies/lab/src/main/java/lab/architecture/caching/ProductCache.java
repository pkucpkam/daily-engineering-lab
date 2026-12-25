package lab.architecture.caching;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * Lớp truy cập Redis. Mọi lỗi Redis dừng lại ở đây: cache là tối ưu, không phải nguồn sự thật,
 * nên Redis chết chỉ được phép làm API chậm đi, không được làm API lỗi.
 */
@Component
public class ProductCache {
    private static final Logger log = LoggerFactory.getLogger(ProductCache.class);

    /** So version và ghi trong cùng một script: Redis chạy script nguyên khối nên không ai chen vào giữa. */
    private static final RedisScript<Long> PUT_IF_NEWER = RedisScript.of("""
            local current = redis.call('GET', KEYS[1])
            if current and cjson.decode(current).version >= tonumber(ARGV[2]) then
                return 0
            end
            redis.call('SET', KEYS[1], ARGV[1], 'PX', ARGV[3])
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final Duration defaultTtl;
    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();
    private final AtomicLong errors = new AtomicLong();

    ProductCache(StringRedisTemplate redis, ObjectMapper json, @Value("${lab.cache-ttl}") Duration defaultTtl) {
        this.redis = redis;
        this.json = json;
        this.defaultTtl = defaultTtl;
    }

    /** "v1" trong key: đổi cấu trúc JSON thì tăng lên v2, bản cũ tự hết hạn thay vì làm hỏng deserialize. */
    public static String key(long id) {
        return "product:v1:" + id;
    }

    public Optional<Product> get(long id) {
        try {
            String value = redis.opsForValue().get(key(id));
            if (value == null) {
                misses.incrementAndGet();
                return Optional.empty();
            }
            Product product = json.readValue(value, Product.class);
            hits.incrementAndGet();
            return Optional.of(product);
        } catch (DataAccessException | JsonProcessingException e) {
            recordError("get", id, e);
            return Optional.empty();
        }
    }

    public void put(Product product) {
        put(product, defaultTtl);
    }

    public void put(Product product, Duration ttl) {
        try {
            redis.opsForValue().set(key(product.id()), toJson(product), ttl);
        } catch (DataAccessException e) {
            recordError("put", product.id(), e);
        }
    }

    /** Chỉ ghi khi bản mới hơn bản đang có. Trả về false nếu bị từ chối vì cũ (hoặc Redis lỗi). */
    public boolean putIfNewer(Product product) {
        try {
            Long written = redis.execute(PUT_IF_NEWER, List.of(key(product.id())),
                    toJson(product), Long.toString(product.version()), Long.toString(defaultTtl.toMillis()));
            return written != null && written == 1;
        } catch (DataAccessException e) {
            recordError("putIfNewer", product.id(), e);
            return false;
        }
    }

    /** Xóa thất bại thì bản cũ còn sống tới hết TTL — đó là lý do mọi key đều phải có TTL. */
    public void evict(long id) {
        try {
            redis.delete(key(id));
        } catch (DataAccessException e) {
            recordError("evict", id, e);
        }
    }

    public CacheStats stats() {
        return new CacheStats(hits.get(), misses.get(), errors.get());
    }

    private String toJson(Product product) {
        try {
            return json.writeValueAsString(product);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Product không serialize được", e);
        }
    }

    private void recordError(String operation, long id, Exception e) {
        errors.incrementAndGet();
        log.warn("cache {} failed for product {}: {}", operation, id, e.toString());
    }
}
