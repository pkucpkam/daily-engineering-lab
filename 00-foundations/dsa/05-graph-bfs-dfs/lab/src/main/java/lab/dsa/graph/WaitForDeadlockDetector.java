package lab.dsa.graph;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Mô phỏng cơ chế phát hiện Deadlock bằng Wait-For Graph:
 * 1) Phân tích Wait-For Graph (TX_A chờ lock đang bị TX_B nắm -> cạnh TX_A -> TX_B; có cycle = deadlock).
 * 2) Tái hiện deadlock thật giữa 2 JVM thread dùng ReentrantLock.lockInterruptibly() để
 *    ThreadMXBean.findDeadlockedThreads() phát hiện được rồi ngắt dọn sạch sẽ trong < 200ms.
 */
public final class WaitForDeadlockDetector {

    public record LockWait(String waitingTx, String holderTx) {
    }

    public static List<String> detectDeadlockInWaitForGraph(List<LockWait> waits) {
        DirectedGraph waitForGraph = new DirectedGraph();
        for (LockWait wait : waits) {
            waitForGraph.addEdge(wait.waitingTx(), wait.holderTx());
        }
        return waitForGraph.findDirectedCycle();
    }

    /**
     * Tạo deadlock thật giữa 2 thread dùng ReentrantLock có thể ngắt (lockInterruptibly)
     * để kiểm chứng JVM ThreadMXBean.findDeadlockedThreads() trả về đúng 2 thread ID bị kẹt.
     */
    public static long[] reproduceAndDetectJvmDeadlock() throws InterruptedException {
        ReentrantLock lockA = new ReentrantLock();
        ReentrantLock lockB = new ReentrantLock();
        CountDownLatch bothAcquiredFirst = new CountDownLatch(2);
        CountDownLatch bothWaitingSecond = new CountDownLatch(2);

        Thread t1 = new Thread(() -> {
            try {
                lockA.lockInterruptibly();
                try {
                    bothAcquiredFirst.countDown();
                    bothAcquiredFirst.await(2, TimeUnit.SECONDS);
                    bothWaitingSecond.countDown();
                    lockB.lockInterruptibly();
                    lockB.unlock();
                } finally {
                    lockA.unlock();
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }, "deadlock-demo-t1");

        Thread t2 = new Thread(() -> {
            try {
                lockB.lockInterruptibly();
                try {
                    bothAcquiredFirst.countDown();
                    bothAcquiredFirst.await(2, TimeUnit.SECONDS);
                    bothWaitingSecond.countDown();
                    lockA.lockInterruptibly();
                    lockA.unlock();
                } finally {
                    lockB.unlock();
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }, "deadlock-demo-t2");

        t1.start();
        t2.start();
        try {
            bothWaitingSecond.await(2, TimeUnit.SECONDS);
            // Đợi ngắn để cả 2 thread thực sự rơi vào trạng thái PARKED/WAITING trên lock đối phương
            Thread.sleep(50);
            ThreadMXBean mxBean = ManagementFactory.getThreadMXBean();
            long[] deadlocked = mxBean.findDeadlockedThreads();
            return deadlocked == null ? new long[0] : deadlocked;
        } finally {
            t1.interrupt();
            t2.interrupt();
            t1.join(2000);
            t2.join(2000);
        }
    }

    public static Map<String, String> formatWaitEdges(List<LockWait> waits) {
        Map<String, String> map = new java.util.LinkedHashMap<>();
        for (LockWait w : waits) {
            map.put(w.waitingTx(), w.holderTx());
        }
        return map;
    }
}

