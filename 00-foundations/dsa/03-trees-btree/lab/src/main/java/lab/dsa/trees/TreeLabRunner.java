package lab.dsa.trees;

import java.util.TreeMap;

/**
 * Runner thực nghiệm cho DSA-03:
 * 1) In cấu trúc từng bước split của B-tree bậc nhỏ (t=2)
 * 2) So sánh BST suy thoái vs TreeMap (Red-Black) vs B-tree (t=64) trên 20.000 key tăng dần
 * 3) Mô phỏng chiều cao B+tree PostgreSQL cho bảng 100 triệu dòng.
 */
public final class TreeLabRunner {

    public static void main(String[] args) {
        System.out.println("=== [1] Minh hoa B-tree (t=2, max 3 keys/node) khi insert va split ===");
        SimpleBTree<Integer, String> smallTree = new SimpleBTree<>(2);
        int[] sampleKeys = {10, 20, 5, 6, 12, 30, 7, 17};
        for (int k : sampleKeys) {
            smallTree.insert(k, "val-" + k);
        }
        System.out.print(smallTree.prettyPrint());
        var hit = smallTree.search(17);
        System.out.printf("Search 17 -> found=%s, nodesVisited=%d, height=%d%n%n",
                hit.found(), hit.nodesVisited(), smallTree.height());

        System.out.println("=== [2] BST suy thoai vs TreeMap (Red-Black) vs B-tree (t=64) voi 20.000 key tang dan ===");
        int count = 20_000;
        NaiveUnbalancedBst<Integer, Integer> skewedBst = new NaiveUnbalancedBst<>();
        TreeMap<Integer, Integer> redBlack = new TreeMap<>();
        SimpleBTree<Integer, Integer> bTree = new SimpleBTree<>(64);

        long t0 = System.nanoTime();
        for (int i = 0; i < count; i++) {
            skewedBst.insert(i, i);
        }
        long bstInsertNs = System.nanoTime() - t0;

        t0 = System.nanoTime();
        for (int i = 0; i < count; i++) {
            redBlack.put(i, i);
        }
        long rbInsertNs = System.nanoTime() - t0;

        t0 = System.nanoTime();
        for (int i = 0; i < count; i++) {
            bTree.insert(i, i);
        }
        long btreeInsertNs = System.nanoTime() - t0;

        int target = count - 1;
        var bstHit = skewedBst.search(target);
        var btreeHit = bTree.search(target);

        System.out.printf("Naive BST (sorted insert) : height=%d | hops(last key)=%d | insert=%.2f ms%n",
                skewedBst.height(), bstHit.nodeHops(), bstInsertNs / 1_000_000.0);
        System.out.printf("TreeMap (Red-Black Tree)  : theoretical height<=%d | insert=%.2f ms%n",
                2 * (int) (Math.log(count + 1) / Math.log(2)), rbInsertNs / 1_000_000.0);
        System.out.printf("SimpleBTree (t=64,max 127): height=%d | nodesVisited(last key)=%d | totalNodes=%d | insert=%.2f ms%n%n",
                bTree.height(), btreeHit.nodesVisited(), bTree.countNodes(), btreeInsertNs / 1_000_000.0);

        System.out.println("=== [3] Mo hinh B+tree PostgreSQL (page 8 KB, BIGINT index) cho 100 trieu dong ===");
        for (double fill : new double[]{0.70, 0.90}) {
            var est = TreeDepthModel.estimatePostgresBigintIndex(100_000_000L, fill);
            System.out.printf("fillFactor=%.0f%% -> fanOut=%d | B+Tree height=%d tang | Red-Black depth=%d..%d tang%n",
                    est.fillFactor() * 100, est.effectiveFanOut(), est.bPlusTreeHeight(),
                    est.redBlackBestHeight(), est.redBlackWorstHeight());
        }
    }
}

