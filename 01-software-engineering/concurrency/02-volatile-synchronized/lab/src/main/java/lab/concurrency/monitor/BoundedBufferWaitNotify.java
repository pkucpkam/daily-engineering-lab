package lab.concurrency.monitor;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Producer-Consumer dùng intrinsic monitor + wait() + notifyAll().
 *
 * <p>Quy tắc bắt buộc:
 * 1) wait()/notifyAll() CHỈ được gọi khi đang giữ monitor của chính object đó.
 * 2) LUÔN bọc wait() trong vòng lặp while (!condition) — không bao giờ dùng if() để chống
 *    spurious wakeup và tình huống consumer khác vừa hớt tay trên trước khi thread tỉnh dậy!
 */
public final class BoundedBufferWaitNotify<T> {

    private final Deque<T> queue;
    private final int capacity;

    public BoundedBufferWaitNotify(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be >= 1");
        }
        this.capacity = capacity;
        this.queue = new ArrayDeque<>(capacity);
    }

    public synchronized void put(T item) throws InterruptedException {
        while (queue.size() == capacity) {
            wait();
        }
        queue.offer(item);
        // Dùng notifyAll() vì cả producer lẫn consumer đều ngủ chung trong 1 WaitSet của monitor this!
        notifyAll();
    }

    public synchronized T take() throws InterruptedException {
        while (queue.isEmpty()) {
            wait();
        }
        T item = queue.poll();
        notifyAll();
        return item;
    }

    public synchronized int size() {
        return queue.size();
    }
}
