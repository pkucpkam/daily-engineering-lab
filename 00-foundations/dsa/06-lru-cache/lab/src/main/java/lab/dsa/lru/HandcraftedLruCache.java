package lab.dsa.lru;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * LRU Cache O(1) tự cài bằng HashMap + Doubly Linked List với 2 sentinel node (head/tail giả).
 *
 * <p>Dùng sentinel head/tail giúp mọi thao tác unlink và moveToHead không cần rẽ nhánh kiểm tra null.
 * Lưu ý: Cấu trúc này KHÔNG thread-safe vì ngay cả get() cũng phải sửa con trỏ prev/next!
 */
public final class HandcraftedLruCache<K, V> {

    private static final class Node<K, V> {
        final K key;
        V value;
        Node<K, V> prev;
        Node<K, V> next;

        Node(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    private final int capacity;
    private final Map<K, Node<K, V>> index;
    private final Node<K, V> head; // Sentinel đầu (gần head.next là MRU - vừa dùng nhất)
    private final Node<K, V> tail; // Sentinel cuối (gần tail.prev là LRU - lâu dùng nhất)

    public HandcraftedLruCache(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("Capacity must be >= 1");
        }
        this.capacity = capacity;
        this.index = HashMap.newHashMap(capacity);
        this.head = new Node<>(null, null);
        this.tail = new Node<>(null, null);
        head.next = tail;
        tail.prev = head;
    }

    public int size() {
        return index.size();
    }

    public int capacity() {
        return capacity;
    }

    public V get(K key) {
        Node<K, V> node = index.get(key);
        if (node == null) {
            return null;
        }
        moveToHead(node);
        return node.value;
    }

    public V put(K key, V value) {
        Objects.requireNonNull(key, "key");
        Node<K, V> existing = index.get(key);
        if (existing != null) {
            V old = existing.value;
            existing.value = value;
            moveToHead(existing);
            return old;
        }
        if (index.size() == capacity) {
            Node<K, V> lru = tail.prev;
            unlink(lru);
            index.remove(lru.key);
        }
        Node<K, V> created = new Node<>(key, value);
        index.put(key, created);
        insertAfterHead(created);
        return null;
    }

    public boolean containsKey(K key) {
        return index.containsKey(key);
    }

    private void moveToHead(Node<K, V> node) {
        unlink(node);
        insertAfterHead(node);
    }

    private void unlink(Node<K, V> node) {
        node.prev.next = node.next;
        node.next.prev = node.prev;
    }

    private void insertAfterHead(Node<K, V> node) {
        Node<K, V> first = head.next;
        node.prev = head;
        node.next = first;
        head.next = node;
        first.prev = node;
    }
}

