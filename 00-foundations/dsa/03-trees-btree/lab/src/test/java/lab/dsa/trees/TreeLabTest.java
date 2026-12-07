package lab.dsa.trees;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class TreeLabTest {

    @Test
    void simpleBTreeMaintainsShallowHeightAndFindsAllInsertedKeys() {
        SimpleBTree<Integer, String> btree = new SimpleBTree<>(64);
        int n = 50_000;
        for (int i = 0; i < n; i++) {
            btree.insert(i, "v-" + i);
        }

        assertThat(btree.size()).isEqualTo(n);
        // Với t = 64 và 50.000 keys, chiều cao thực tế chỉ 3 tầng (tầng 3 chứa tới > 64^2 * ... keys)
        assertThat(btree.height()).isLessThanOrEqualTo(3);

        var hit = btree.search(42_123);
        assertThat(hit.found()).isTrue();
        assertThat(hit.value()).isEqualTo("v-42123");
        assertThat(hit.nodesVisited()).isEqualTo(btree.height());

        var miss = btree.search(-1);
        assertThat(miss.found()).isFalse();
    }

    @Test
    void simpleBTreeHandlesRandomUpdatesAndSplitsCorrectly() {
        SimpleBTree<Integer, Integer> btree = new SimpleBTree<>(3);
        Random rnd = new Random(42);
        int[] keys = rnd.ints(2_000, 0, 10_000).distinct().toArray();
        for (int k : keys) {
            btree.insert(k, k * 10);
        }
        // Cập nhật giá trị key đã tồn tại không làm tăng size
        btree.insert(keys[0], -999);
        assertThat(btree.size()).isEqualTo(keys.length);
        assertThat(btree.search(keys[0]).value()).isEqualTo(-999);

        for (int i = 1; i < keys.length; i++) {
            var res = btree.search(keys[i]);
            assertThat(res.found()).isTrue();
            assertThat(res.value()).isEqualTo(keys[i] * 10);
        }
    }

    @Test
    void naiveBstDegeneratesOnSequentialInsertsWhileBTreeStaysFlat() {
        int n = 5_000;
        NaiveUnbalancedBst<Integer, Integer> bst = new NaiveUnbalancedBst<>();
        SimpleBTree<Integer, Integer> btree = new SimpleBTree<>(32);
        for (int i = 0; i < n; i++) {
            bst.insert(i, i);
            btree.insert(i, i);
        }

        assertThat(bst.height()).isEqualTo(n);
        assertThat(bst.search(n - 1).nodeHops()).isEqualTo(n);

        assertThat(btree.height()).isLessThanOrEqualTo(3);
        assertThat(btree.search(n - 1).nodesVisited()).isLessThanOrEqualTo(3);
    }

    @Test
    void postgresBPlusTreeDepthFor100MillionRowsIsThreeToFourLevels() {
        var realistic = TreeDepthModel.estimatePostgresBigintIndex(100_000_000L, 0.70);
        var compact = TreeDepthModel.estimatePostgresBigintIndex(100_000_000L, 0.90);

        assertThat(realistic.bPlusTreeHeight()).isBetween(3, 4);
        assertThat(compact.bPlusTreeHeight()).isBetween(3, 4);
        assertThat(realistic.redBlackBestHeight()).isGreaterThanOrEqualTo(27);
    }
}

