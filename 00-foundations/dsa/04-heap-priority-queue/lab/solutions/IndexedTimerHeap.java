package lab.dsa.heap.solutions;

import java.util.ArrayList;
import java.util.List;

/**
 * Lời giải tham khảo cho E7/E8: Indexed Min-Heap (mô phỏng cơ chế của
 * ScheduledThreadPoolExecutor.DelayedWorkQueue giữ heapIndex bên trong task)
 * cho phép hủy (cancel/remove) bất kỳ task nào trong O(log N) thay vì quét O(N).
 */
public final class IndexedTimerHeap {

    public static final class TimerTask {
        final String id;
        final long triggerAtMs;
        int heapIndex = -1;

        TimerTask(String id, long triggerAtMs) {
            this.id = id;
            this.triggerAtMs = triggerAtMs;
        }
    }

    private final List<TimerTask> queue = new ArrayList<>();

    public void schedule(TimerTask task) {
        queue.add(task);
        int idx = queue.size() - 1;
        task.heapIndex = idx;
        siftUp(idx, task);
    }

    /**
     * Hủy task trong O(log N) nhờ biết chính xác heapIndex của task trong mảng.
     */
    public boolean cancel(TimerTask task) {
        int idx = task.heapIndex;
        if (idx < 0 || idx >= queue.size() || queue.get(idx) != task) {
            return false;
        }
        int lastIdx = queue.size() - 1;
        TimerTask moved = queue.remove(lastIdx);
        task.heapIndex = -1;
        if (idx != lastIdx) {
            siftDown(idx, moved);
            if (queue.get(idx) == moved) {
                siftUp(idx, moved);
            }
        }
        return true;
    }

    public TimerTask pollDue(long nowMs) {
        if (queue.isEmpty() || queue.getFirst().triggerAtMs > nowMs) {
            return null;
        }
        TimerTask top = queue.getFirst();
        top.heapIndex = -1;
        int lastIdx = queue.size() - 1;
        TimerTask moved = queue.remove(lastIdx);
        if (lastIdx > 0) {
            siftDown(0, moved);
        }
        return top;
    }

    public int size() {
        return queue.size();
    }

    private void siftUp(int idx, TimerTask key) {
        while (idx > 0) {
            int parentIdx = (idx - 1) >>> 1;
            TimerTask parent = queue.get(parentIdx);
            if (key.triggerAtMs >= parent.triggerAtMs) {
                break;
            }
            queue.set(idx, parent);
            parent.heapIndex = idx;
            idx = parentIdx;
        }
        queue.set(idx, key);
        key.heapIndex = idx;
    }

    private void siftDown(int idx, TimerTask key) {
        int half = queue.size() >>> 1;
        while (idx < half) {
            int childIdx = (idx << 1) + 1;
            TimerTask bestChild = queue.get(childIdx);
            int rightIdx = childIdx + 1;
            if (rightIdx < queue.size() && queue.get(rightIdx).triggerAtMs < bestChild.triggerAtMs) {
                childIdx = rightIdx;
                bestChild = queue.get(rightIdx);
            }
            if (key.triggerAtMs <= bestChild.triggerAtMs) {
                break;
            }
            queue.set(idx, bestChild);
            bestChild.heapIndex = idx;
            idx = childIdx;
        }
        queue.set(idx, key);
        key.heapIndex = idx;
    }

    public static void main(String[] args) {
        IndexedTimerHeap timerHeap = new IndexedTimerHeap();
        TimerTask t1 = new TimerTask("heartbeat", 100);
        TimerTask t2 = new TimerTask("timeout-order-99", 50);
        TimerTask t3 = new TimerTask("cleanup", 200);

        timerHeap.schedule(t1);
        timerHeap.schedule(t2);
        timerHeap.schedule(t3);
        System.out.println("Cancel timeout-order-99 in O(log N): " + timerHeap.cancel(t2));
        System.out.println("Next due at 150ms: " + timerHeap.pollDue(150).id + " | remaining=" + timerHeap.size());
    }
}

