package lab.architecture.caching;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.transaction.support.TransactionTemplate;

/** Những mặc định của Spring Cache + Redis mà bạn phải tự đổi. */
class SpringCacheDefaultsTest extends IntegrationTestBase {
    @Autowired
    RedisConnectionFactory connectionFactory;
    @Autowired
    TransactionTemplate tx;

    @Test
    void defaultConfigurationHasNoTtl() {
        Cache prices = manager(RedisCacheConfiguration.defaultCacheConfig(), false).getCache("prices");

        prices.put("1", "100");

        assertThat(redis.getExpire("prices::1")).isEqualTo(-1); // sống mãi
    }

    @Test
    void entryTtlIsApplied() {
        Cache prices = manager(RedisCacheConfiguration.defaultCacheConfig().entryTtl(Duration.ofMinutes(5)), false)
                .getCache("prices");

        prices.put("1", "100");

        assertThat(redis.getExpire("prices::1")).isBetween(1L, 300L);
    }

    @Test
    void evictRunsImmediatelyUnlessManagerIsTransactionAware() {
        assertThat(isPresentInsideTransactionAfterEvict(false)).isFalse();
        assertThat(isPresentInsideTransactionAfterEvict(true)).isTrue(); // hoãn tới sau commit
        assertThat(redis.hasKey("prices::1")).isFalse();
    }

    private boolean isPresentInsideTransactionAfterEvict(boolean transactionAware) {
        Cache prices = manager(RedisCacheConfiguration.defaultCacheConfig(), transactionAware).getCache("prices");
        prices.put("1", "100");
        return Boolean.TRUE.equals(tx.execute(status -> {
            prices.evict("1");
            return redis.hasKey("prices::1");
        }));
    }

    private RedisCacheManager manager(RedisCacheConfiguration configuration, boolean transactionAware) {
        RedisCacheManager.RedisCacheManagerBuilder builder =
                RedisCacheManager.builder(connectionFactory).cacheDefaults(configuration);
        RedisCacheManager manager = (transactionAware ? builder.transactionAware() : builder).build();
        manager.afterPropertiesSet();
        return manager;
    }
}
