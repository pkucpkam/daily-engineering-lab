package lab.dsa.trees;

/**
 * BST không tự cân bằng (iterative để tránh StackOverflowError khi đo chiều cao với dữ liệu đã sort)
 * dùng để so sánh trực quan sự suy thoái O(N) khi insert dữ liệu tăng dần (như auto-increment ID).
 */
public final class NaiveUnbalancedBst<K extends Comparable<K>, V> {

    private static final class Node<K, V> {
        final K key;
        V value;
        Node<K, V> left;
        Node<K, V> right;

        Node(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    public record LookupStats(boolean found, int nodeHops) {
    }

    private Node<K, V> root;
    private int maxDepth;

    public void insert(K key, V value) {
        if (root == null) {
            root = new Node<>(key, value);
            maxDepth = 1;
            return;
        }
        Node<K, V> cur = root;
        int depth = 1;
        while (true) {
            depth++;
            int cmp = key.compareTo(cur.key);
            if (cmp == 0) {
                cur.value = value;
                return;
            }
            if (cmp < 0) {
                if (cur.left == null) {
                    cur.left = new Node<>(key, value);
                    maxDepth = Math.max(maxDepth, depth);
                    return;
                }
                cur = cur.left;
            } else {
                if (cur.right == null) {
                    cur.right = new Node<>(key, value);
                    maxDepth = Math.max(maxDepth, depth);
                    return;
                }
                cur = cur.right;
            }
        }
    }

    public LookupStats search(K key) {
        int hops = 0;
        Node<K, V> cur = root;
        while (cur != null) {
            hops++;
            int cmp = key.compareTo(cur.key);
            if (cmp == 0) {
                return new LookupStats(true, hops);
            }
            cur = cmp < 0 ? cur.left : cur.right;
        }
        return new LookupStats(false, hops);
    }

    public int height() {
        return maxDepth;
    }
}

