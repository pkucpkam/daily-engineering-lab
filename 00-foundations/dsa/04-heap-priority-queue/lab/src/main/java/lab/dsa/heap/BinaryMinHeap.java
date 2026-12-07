package lab.dsa.heap;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Objects;

/**
 * Binary Min-Heap dựa trên mảng phẳng (0-indexed):
 * - parent(i) = (i - 1) >>> 1
 * - left(i)   = (i << 1) + 1
 * - right(i)  = (i << 1) + 2
 *
 * <p>Hỗ trợ cả Floyd bottom-up heapify O(N) và replaceRoot tối ưu cho bài toán Top-K streaming
 * (chỉ 1 lần siftDown thay vì poll + offer tốn 2 lần dịch chuyển).
 */
public final class BinaryMinHeap<T> {

    private Object[] heap;
    private int size;
    private final Comparator<? super T> comparator;

    public BinaryMinHeap(int initialCapacity, Comparator<? super T> comparator) {
        if (initialCapacity < 1) {
            throw new IllegalArgumentException("Initial capacity must be >= 1");
        }
        this.heap = new Object[initialCapacity];
        this.comparator = Objects.requireNonNull(comparator, "comparator");
    }

    /**
     * Xây heap từ mảng sẵn có bằng thuật toán Floyd bottom-up heapify trong O(N).
     * Bỏ qua nửa sau là lá (i >= n / 2), chỉ siftDown từ phần tử internal cuối cùng về root 0.
     */
    @SuppressWarnings("unchecked")
    public static <T> BinaryMinHeap<T> heapify(T[] items, Comparator<? super T> comparator) {
        BinaryMinHeap<T> h = new BinaryMinHeap<>(Math.max(1, items.length), comparator);
        h.heap = Arrays.copyOf(items, items.length, Object[].class);
        h.size = items.length;
        for (int i = (h.size >>> 1) - 1; i >= 0; i--) {
            h.siftDown(i, (T) h.heap[i]);
        }
        return h;
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    @SuppressWarnings("unchecked")
    public T peek() {
        return size == 0 ? null : (T) heap[0];
    }

    public void offer(T item) {
        Objects.requireNonNull(item, "Heap does not permit null elements");
        if (size == heap.length) {
            heap = Arrays.copyOf(heap, heap.length << 1);
        }
        siftUp(size, item);
        size++;
    }

    @SuppressWarnings("unchecked")
    public T poll() {
        if (size == 0) {
            return null;
        }
        T result = (T) heap[0];
        int last = --size;
        T moved = (T) heap[last];
        heap[last] = null;
        if (last > 0) {
            siftDown(0, moved);
        }
        return result;
    }

    /**
     * Thay thế root (phần tử nhỏ nhất) bằng phần tử mới và chỉ siftDown đúng 1 lần O(log K).
     */
    @SuppressWarnings("unchecked")
    public T replaceRoot(T newItem) {
        Objects.requireNonNull(newItem, "Heap does not permit null elements");
        if (size == 0) {
            offer(newItem);
            return null;
        }
        T oldRoot = (T) heap[0];
        siftDown(0, newItem);
        return oldRoot;
    }

    @SuppressWarnings("unchecked")
    private void siftUp(int idx, T x) {
        while (idx > 0) {
            int parentIdx = (idx - 1) >>> 1;
            T parent = (T) heap[parentIdx];
            if (comparator.compare(x, parent) >= 0) {
                break;
            }
            heap[idx] = parent;
            idx = parentIdx;
        }
        heap[idx] = x;
    }

    @SuppressWarnings("unchecked")
    private void siftDown(int idx, T x) {
        int half = size >>> 1;
        while (idx < half) {
            int childIdx = (idx << 1) + 1;
            Object bestChild = heap[childIdx];
            int rightIdx = childIdx + 1;
            if (rightIdx < size && comparator.compare((T) heap[rightIdx], (T) bestChild) < 0) {
                childIdx = rightIdx;
                bestChild = heap[rightIdx];
            }
            if (comparator.compare(x, (T) bestChild) <= 0) {
                break;
            }
            heap[idx] = bestChild;
            idx = childIdx;
        }
        heap[idx] = x;
    }
}

