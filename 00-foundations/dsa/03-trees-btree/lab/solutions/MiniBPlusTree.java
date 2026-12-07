package lab.dsa.trees.solutions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lời giải tham khảo bài L2/L3: Mini B+Tree minh họa điểm khác biệt cốt lõi với B-tree:
 * - Internal node chỉ chứa routing keys + child pointers (fan-out cao nhất)
 * - Dữ liệu thực nằm ở tầng leaf và các leaf nối nhau bằng con trỏ nextLeaf
 *   giúp range query BETWEEN [from, to] lướt ngang O(log_B N + K) không cần quay lại internal node.
 */
public final class MiniBPlusTree<K extends Comparable<K>, V> {

    private sealed interface Node<K extends Comparable<K>, V> permits InternalNode, LeafNode {
        K firstKey();
    }

    private static final class InternalNode<K extends Comparable<K>, V> implements Node<K, V> {
        final List<K> keys = new ArrayList<>();
        final List<Node<K, V>> children = new ArrayList<>();

        @Override
        public K firstKey() {
            return children.getFirst().firstKey();
        }
    }

    private static final class LeafNode<K extends Comparable<K>, V> implements Node<K, V> {
        final List<K> keys = new ArrayList<>();
        final List<V> values = new ArrayList<>();
        LeafNode<K, V> next;

        @Override
        public K firstKey() {
            return keys.getFirst();
        }
    }

    public record Entry<K, V>(K key, V value) {
    }

    private final int maxKeysPerNode;
    private Node<K, V> root;

    public MiniBPlusTree(int order) {
        if (order < 3) {
            throw new IllegalArgumentException("Order must be >= 3");
        }
        this.maxKeysPerNode = order - 1;
        this.root = new LeafNode<>();
    }

    public void insert(K key, V value) {
        SplitResult<K, V> split = insertRecursive(root, key, value);
        if (split != null) {
            InternalNode<K, V> newRoot = new InternalNode<>();
            newRoot.keys.add(split.promotedKey);
            newRoot.children.add(root);
            newRoot.children.add(split.rightNode);
            root = newRoot;
        }
    }

    public List<Entry<K, V>> rangeScan(K fromInclusive, K toInclusive) {
        LeafNode<K, V> leaf = findLeaf(root, fromInclusive);
        List<Entry<K, V>> result = new ArrayList<>();
        while (leaf != null) {
            for (int i = 0; i < leaf.keys.size(); i++) {
                K k = leaf.keys.get(i);
                if (k.compareTo(toInclusive) > 0) {
                    return result;
                }
                if (k.compareTo(fromInclusive) >= 0) {
                    result.add(new Entry<>(k, leaf.values.get(i)));
                }
            }
            leaf = leaf.next;
        }
        return result;
    }

    private LeafNode<K, V> findLeaf(Node<K, V> node, K key) {
        Node<K, V> cur = node;
        while (cur instanceof InternalNode<K, V> internal) {
            int idx = childIndex(internal.keys, key);
            cur = internal.children.get(idx);
        }
        return (LeafNode<K, V>) cur;
    }

    private record SplitResult<K extends Comparable<K>, V>(K promotedKey, Node<K, V> rightNode) {
    }

    private SplitResult<K, V> insertRecursive(Node<K, V> node, K key, V value) {
        if (node instanceof LeafNode<K, V> leaf) {
            int pos = Collections.binarySearch(leaf.keys, key);
            if (pos >= 0) {
                leaf.values.set(pos, value);
                return null;
            }
            int insertIdx = -pos - 1;
            leaf.keys.add(insertIdx, key);
            leaf.values.add(insertIdx, value);
            if (leaf.keys.size() <= maxKeysPerNode) {
                return null;
            }
            int mid = leaf.keys.size() / 2;
            LeafNode<K, V> right = new LeafNode<>();
            right.keys.addAll(leaf.keys.subList(mid, leaf.keys.size()));
            right.values.addAll(leaf.values.subList(mid, leaf.values.size()));
            leaf.keys.subList(mid, leaf.keys.size()).clear();
            leaf.values.subList(mid, leaf.values.size()).clear();
            right.next = leaf.next;
            leaf.next = right;
            // B+Tree giữ lại key ở leaf và chỉ copy khóa nhỏ nhất bên phải lên internal node
            return new SplitResult<>(right.keys.getFirst(), right);
        }

        InternalNode<K, V> internal = (InternalNode<K, V>) node;
        int idx = childIndex(internal.keys, key);
        SplitResult<K, V> childSplit = insertRecursive(internal.children.get(idx), key, value);
        if (childSplit == null) {
            return null;
        }
        internal.keys.add(idx, childSplit.promotedKey);
        internal.children.add(idx + 1, childSplit.rightNode);
        if (internal.keys.size() <= maxKeysPerNode) {
            return null;
        }
        int mid = internal.keys.size() / 2;
        K pushUp = internal.keys.get(mid);
        InternalNode<K, V> right = new InternalNode<>();
        right.keys.addAll(internal.keys.subList(mid + 1, internal.keys.size()));
        right.children.addAll(internal.children.subList(mid + 1, internal.children.size()));
        internal.keys.subList(mid, internal.keys.size()).clear();
        internal.children.subList(mid + 1, internal.children.size()).clear();
        return new SplitResult<>(pushUp, right);
    }

    private int childIndex(List<K> routingKeys, K key) {
        int i = 0;
        while (i < routingKeys.size() && key.compareTo(routingKeys.get(i)) >= 0) {
            i++;
        }
        return i;
    }

    public static void main(String[] args) {
        MiniBPlusTree<Integer, String> bpt = new MiniBPlusTree<>(4);
        for (int i = 1; i <= 20; i++) {
            bpt.insert(i * 10, "order-" + (i * 10));
        }
        System.out.println("Range [55..115]: " + bpt.rangeScan(55, 115));
    }
}

