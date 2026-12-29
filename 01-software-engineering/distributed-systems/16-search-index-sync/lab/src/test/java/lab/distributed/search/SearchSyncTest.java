package lab.distributed.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import lab.distributed.search.ProductIndexer.ProductChanged;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SearchSyncTest {
    private static final String ALIAS = "products";
    private static final String OLD = "products_v1";
    private static final String NEW = "products_v2";
    private final SearchCluster cluster = new SearchCluster();
    private ProductIndexer indexer;

    @BeforeEach
    void createIndex() {
        cluster.createIndex(OLD);
        cluster.pointAlias(ALIAS, OLD);
        indexer = new ProductIndexer(cluster, OLD);
    }

    /** DB ghi "đỏ" rồi "xanh", nhưng hai lời gọi tới index đảo thứ tự. Không lỗi nào được báo. */
    @Test
    void dualWriteCanKeepTheOldValueForever() {
        cluster.putWithoutVersion(OLD, 1, "áo xanh");
        cluster.putWithoutVersion(OLD, 1, "áo đỏ");
        assertThat(cluster.search(ALIAS, "áo")).containsExactly("áo đỏ");
    }

    @Test
    void versionMakesOrderAndDuplicatesIrrelevant() {
        indexer.handle(changed(1, "áo xanh", 2));
        indexer.handle(changed(1, "áo đỏ", 1));
        indexer.handle(changed(1, "áo xanh", 2));
        assertThat(cluster.search(ALIAS, "áo")).containsExactly("áo xanh");
    }

    @Test
    void lateEventDoesNotReviveADeletedProduct() {
        indexer.handle(new ProductChanged(1, "", 3, true));
        indexer.handle(changed(1, "áo đỏ", 2));
        assertThat(cluster.search(ALIAS, "áo")).isEmpty();
    }

    @Test
    void rebuildingWithoutDualWritesLosesChanges() {
        indexer.handle(changed(1, "áo đỏ", 1));
        List<ProductChanged> snapshot = List.of(changed(1, "áo đỏ", 1));
        cluster.createIndex(NEW);
        indexer.handle(changed(1, "áo xanh", 2));   // xảy ra trong lúc đang chép
        indexer.backfill(NEW, snapshot);
        cluster.pointAlias(ALIAS, NEW);
        assertThat(cluster.search(ALIAS, "áo")).containsExactly("áo đỏ");
    }

    @Test
    void rebuildingWithDualWritesLosesNothing() {
        indexer.handle(changed(1, "áo đỏ", 1));
        indexer.handle(changed(2, "quần đen", 1));
        cluster.createIndex(NEW);
        indexer.alsoWriteTo(NEW);                   // ghi song song TRƯỚC, chụp dữ liệu SAU
        List<ProductChanged> snapshot = List.of(changed(1, "áo đỏ", 1), changed(2, "quần đen", 1));
        indexer.handle(changed(1, "áo xanh", 2));
        indexer.handle(new ProductChanged(2, "", 2, true));
        indexer.backfill(NEW, snapshot);

        cluster.pointAlias(ALIAS, NEW);
        indexer.stopWritingTo(OLD);
        assertThat(cluster.search(ALIAS, "áo")).containsExactly("áo xanh");
        assertThat(cluster.search(ALIAS, "quần")).isEmpty();
    }

    private static ProductChanged changed(long id, String name, long version) {
        return new ProductChanged(id, name, version, false);
    }
}
