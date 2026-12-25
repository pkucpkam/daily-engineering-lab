package lab.architecture.caching;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.testcontainers.DockerClientFactory;

class CacheAsideTest extends IntegrationTestBase {

    @Test
    void secondReadIsServedFromCache() {
        long before = repository.readCount();

        Product first = service.find(1).orElseThrow();
        Product second = service.find(1).orElseThrow();

        assertThat(second).isEqualTo(first);
        assertThat(repository.readCount() - before).isEqualTo(1);
        assertThat(redis.getExpire(ProductCache.key(1), TimeUnit.SECONDS)).isBetween(1L, 60L);
    }

    @Test
    void changePriceEvictsAfterCommit() {
        service.find(2);

        service.changePrice(2, 777);

        assertThat(cache.get(2)).isEmpty();
        assertThat(service.find(2).orElseThrow().price()).isEqualTo(777);
    }

    @Test
    void entryDisappearsWhenTtlExpires() throws InterruptedException {
        cache.put(repository.find(3).orElseThrow(), Duration.ofMillis(100));
        assertThat(cache.get(3)).isPresent();

        Thread.sleep(150);

        assertThat(cache.get(3)).isEmpty();
    }

    /** SET thường xóa luôn TTL đang có — key trở thành bất tử nếu quên truyền TTL. */
    @Test
    void plainSetDropsExistingTtl() {
        redis.opsForValue().set("k", "v1", Duration.ofSeconds(60));

        redis.opsForValue().set("k", "v2");

        assertThat(redis.getExpire("k")).isEqualTo(-1);
    }

    /** Redis treo (không phải chết): kết nối còn đó nhưng không trả lời — trường hợp khó nhất. */
    @Test
    void frozenRedisMakesReadsSlowerButNotFailing() {
        long errorsBefore = cache.stats().errors();
        var docker = DockerClientFactory.lazyClient();
        docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            long start = System.nanoTime();
            assertThat(service.find(4)).isPresent();
            Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

            // GET timeout 200 ms + SET timeout 200 ms: mỗi request trả giá hai lần
            System.out.println("read while Redis frozen: " + elapsed.toMillis() + " ms");
            assertThat(elapsed).isBetween(Duration.ofMillis(350), Duration.ofSeconds(2));
            assertThat(cache.stats().errors() - errorsBefore).isEqualTo(2);
        } finally {
            docker.unpauseContainerCmd(REDIS.getContainerId()).exec();
        }
    }
}
