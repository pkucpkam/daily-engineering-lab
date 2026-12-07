package lab.dsa.trees;

import java.util.ArrayList;
import java.util.List;

/**
 * Cài đặt B-tree chuẩn CLRS với bậc tối thiểu (minimum degree) t >= 2.
 *
 * <p>Mỗi node chứa từ (t - 1) đến (2t - 1) key (ngoại trừ root có thể ít hơn),
 * và có tối đa 2t con. Dùng proactive split (tách node đầy trên đường đi xuống)
 * để chỉ cần một lượt duyệt từ root xuống lá khi insert.
 */
public final class SimpleBTree<K extends Comparable<K>, V> {

    public record SearchResult<V>(boolean found, V value, int nodesVisited) {
    }

    static final class Node<K extends Comparable<K>, V> {
        final List<K> keys;
        final List<V> values;
        final List<Node<K, V>> children;
        boolean leaf;

        Node(boolean leaf, int maxKeys) {
            this.leaf = leaf;
            this.keys = new ArrayList<>(maxKeys);
            this.values = new ArrayList<>(maxKeys);
            this.children = leaf ? List.of() : new ArrayList<>(maxKeys + 1);
        }

        Node(boolean leaf, int maxKeys, boolean mutableChildren) {
            this.leaf = leaf;
            this.keys = new ArrayList<>(maxKeys);
            this.values = new ArrayList<>(maxKeys);
            this.children = mutableChildren ? new ArrayList<>(maxKeys + 1) : List.of();
        }
    }

    private final int t;
    private final int maxKeys;
    private Node<K, V> root;
    private int size;

    public SimpleBTree(int minimumDegree) {
        if (minimumDegree < 2) {
            throw new IllegalArgumentException("Minimum degree t must be >= 2, got: " + minimumDegree);
        }
        this.t = minimumDegree;
        this.maxKeys = 2 * minimumDegree - 1;
        this.root = new Node<>(true, maxKeys, false);
    }

    public int minimumDegree() {
        return t;
    }

    public int size() {
        return size;
    }

    public int height() {
        int h = 1;
        Node<K, V> cur = root;
        while (!cur.leaf) {
            h++;
            cur = cur.children.getFirst();
        }
        return size == 0 ? 0 : h;
    }

    public SearchResult<V> search(K key) {
        int visited = 0;
        Node<K, V> cur = root;
        while (true) {
            visited++;
            int idx = lowerBound(cur.keys, key);
            if (idx < cur.keys.size() && cur.keys.get(idx).compareTo(key) == 0) {
                return new SearchResult<>(true, cur.values.get(idx), visited);
            }
            if (cur.leaf) {
                return new SearchResult<>(false, null, visited);
            }
            cur = cur.children.get(idx);
        }
    }

    public void insert(K key, V value) {
        if (updateIfPresent(root, key, value)) {
            return;
        }
        if (root.keys.size() == maxKeys) {
            Node<K, V> newRoot = new Node<>(false, maxKeys, true);
            newRoot.children.add(root);
            splitChild(newRoot, 0);
            root = newRoot;
        }
        insertNonFull(root, key, value);
        size++;
    }

    private boolean updateIfPresent(Node<K, V> node, K key, V value) {
        int idx = lowerBound(node.keys, key);
        if (idx < node.keys.size() && node.keys.get(idx).compareTo(key) == 0) {
            node.values.set(idx, value);
            return true;
        }
        if (node.leaf) {
            return false;
        }
        return updateIfPresent(node.children.get(idx), key, value);
    }

    private void insertNonFull(Node<K, V> node, K key, V value) {
        int idx = lowerBound(node.keys, key);
        if (node.leaf) {
            node.keys.add(idx, key);
            node.values.add(idx, value);
            return;
        }
        Node<K, V> child = node.children.get(idx);
        if (child.keys.size() == maxKeys) {
            splitChild(node, idx);
            // Sau khi đẩy median lên node[idx], quyết định rẽ trái hay phải
            if (key.compareTo(node.keys.get(idx)) > 0) {
                idx++;
            }
        }
        insertNonFull(node.children.get(idx), key, value);
    }

    /**
     * Tách child đầy (2t - 1 keys) tại parent.children[childIndex] thành 2 node (t - 1 keys mỗi bên),
     * đẩy key trung vị (index t - 1) lên parent.
     */
    private void splitChild(Node<K, V> parent, int childIndex) {
        Node<K, V> fullChild = parent.children.get(childIndex);
        Node<K, V> rightNode = new Node<>(fullChild.leaf, maxKeys, !fullChild.leaf);

        int mid = t - 1;
        K medianKey = fullChild.keys.get(mid);
        V medianVal = fullChild.values.get(mid);

        for (int j = mid + 1; j < maxKeys; j++) {
            rightNode.keys.add(fullChild.keys.get(j));
            rightNode.values.add(fullChild.values.get(j));
        }
        if (!fullChild.leaf) {
            for (int j = t; j <= maxKeys; j++) {
                rightNode.children.add(fullChild.children.get(j));
            }
            fullChild.children.subList(t, fullChild.children.size()).clear();
        }
        fullChild.keys.subList(mid, fullChild.keys.size()).clear();
        fullChild.values.subList(mid, fullChild.values.size()).clear();

        parent.keys.add(childIndex, medianKey);
        parent.values.add(childIndex, medianVal);
        parent.children.add(childIndex + 1, rightNode);
    }

    private int lowerBound(List<K> keys, K target) {
        int lo = 0;
        int hi = keys.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (keys.get(mid).compareTo(target) < 0) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    public int countNodes() {
        return countNodes(root);
    }

    private int countNodes(Node<K, V> node) {
        int count = 1;
        if (!node.leaf) {
            for (Node<K, V> child : node.children) {
                count += countNodes(child);
            }
        }
        return count;
    }

    public String prettyPrint() {
        StringBuilder sb = new StringBuilder();
        prettyPrint(root, 0, sb);
        return sb.toString();
    }

    private void prettyPrint(Node<K, V> node, int level, StringBuilder sb) {
        sb.append("  ".repeat(level))
                .append("L").append(level)
                .append(node.leaf ? " [LEAF] " : " [INT ] ")
                .append(node.keys)
                .append(System.lineSeparator());
        if (!node.leaf) {
            for (Node<K, V> child : node.children) {
                prettyPrint(child, level + 1, sb);
            }
        }
    }
}

