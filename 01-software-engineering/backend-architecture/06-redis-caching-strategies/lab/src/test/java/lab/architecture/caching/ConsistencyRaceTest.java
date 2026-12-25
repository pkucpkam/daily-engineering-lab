package lab.architecture.caching;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Mỗi test đi qua đúng một thứ tự đan xen, viết tuần tự để đọc được như kịch bản.
 * R = reader, W = writer.
 */
class ConsistencyRaceTest extends IntegrationTestBase {
    @Autowired
    TransactionTemplate tx;

    @Test
    void deleteThenUpdate_readerRefillsOldValue() {
        long id = 10;
        service.find(id);

        cache.evict(id);                                      // W xóa cache
        Product old = repository.find(id).orElseThrow();      // R miss, đọc DB: còn giá trị cũ
        cache.put(old);                                       // R nạp cache
        repository.updatePrice(id, 999);                      // W ghi DB

        assertStale(id);
    }

    @Test
    void updateThenSet_twoWritersFinishInOppositeOrder() {
        long id = 11;

        repository.updatePrice(id, 100);                      // W1 ghi DB
        Product fromW1 = repository.find(id).orElseThrow();
        repository.updatePrice(id, 200);                      // W2 ghi DB
        cache.put(repository.find(id).orElseThrow());         // W2 ghi cache
        cache.put(fromW1);                                    // W1 bị GC pause, giờ mới ghi cache

        assertStale(id);
    }

    /** Thứ tự khuyên dùng vẫn có khe hở: cần miss + reader chậm hơn cả lần ghi DB lẫn lần xóa. */
    @Test
    void updateThenDelete_slowReaderCanStillLeaveStaleValue() {
        long id = 12;

        Product old = repository.find(id).orElseThrow();      // R miss, đọc DB rồi bị dừng
        repository.updatePrice(id, 999);                      // W ghi DB
        cache.evict(id);                                      // W xóa cache (đang trống)
        cache.put(old);                                       // R chạy tiếp, ghi giá trị cũ

        assertStale(id);
    }

    @Test
    void deleteInsideTransaction_readerRefillsBeforeCommit() {
        long id = 13;
        service.find(id);

        tx.executeWithoutResult(status -> {
            repository.updatePrice(id, 999);
            cache.evict(id);                                  // W xóa khi CHƯA commit
            CompletableFuture.runAsync(() -> service.find(id)).join(); // R ở connection khác: thấy bản đã commit = cũ
        });

        assertStale(id);
    }

    @Test
    void versionedSet_rejectsLateOldValue() {
        long id = 14;

        Product old = repository.find(id).orElseThrow();      // R đọc DB rồi bị dừng
        repository.updatePrice(id, 999);                      // W ghi DB
        assertThat(cache.putIfNewer(repository.find(id).orElseThrow())).isTrue();
        assertThat(cache.putIfNewer(old)).isFalse();          // R ghi muộn: bị từ chối

        assertThat(cache.get(id).orElseThrow().version()).isEqualTo(repository.currentVersion(id));
    }

    private void assertStale(long id) {
        assertThat(cache.get(id).orElseThrow().version())
                .as("cache giữ version cũ hơn DB")
                .isLessThan(repository.currentVersion(id));
    }
}
