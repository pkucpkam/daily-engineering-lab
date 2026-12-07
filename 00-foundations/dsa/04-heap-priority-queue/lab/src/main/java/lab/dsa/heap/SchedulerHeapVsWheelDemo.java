package lab.dsa.heap;

import java.util.PriorityQueue;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Minh họa cấu trúc dữ liệu đằng sau ScheduledThreadPoolExecutor (DelayedWorkQueue = Min-Heap)
 * và so sánh hiệu năng insert/tick với Hashed Timing Wheel đơn giản.
 */
public final class SchedulerHeapVsWheelDemo {

    public record SchedulerInspection(
            String internalQueueClass,
            int scheduledCount,
            boolean removeOnCancelEnabled) {
    }

    public record BenchmarkReport(
            int timerCount,
            long priorityQueueOfferPollUs,
            long hashedWheelScheduleTickUs) {
    }

    /**
     * Hashed Timing Wheel tối giản (mảng vòng bucket các linked list theo tick slot)
     * minh họa lý do Netty / Kafka dùng Timer Wheel khi có hàng trăm nghìn timer ngắn hạn:
     * O(1) schedule thay vì O(log N) heap siftUp.
     */
    static final class MiniTimingWheel {
        private static final class TimerNode {
            final int rounds;
            final Runnable task;
            TimerNode next;

            TimerNode(int rounds, Runnable task, TimerNode next) {
                this.rounds = rounds;
                this.task = task;
                this.next = next;
            }
        }

        private final TimerNode[] buckets;
        private final int mask;
        private int currentTick;

        MiniTimingWheel(int wheelSizePowerOfTwo) {
            this.buckets = new TimerNode[wheelSizePowerOfTwo];
            this.mask = wheelSizePowerOfTwo - 1;
        }

        void schedule(int delayTicks, Runnable task) {
            int ticks = Math.max(1, delayTicks);
            int totalTicks = currentTick + ticks;
            int slot = totalTicks & mask;
            int rounds = (ticks - 1) / buckets.length;
            buckets[slot] = new TimerNode(rounds, task, buckets[slot]);
        }

        int advanceOneTick() {
            currentTick++;
            int slot = currentTick & mask;
            TimerNode head = buckets[slot];
            TimerNode remaining = null;
            int executed = 0;
            while (head != null) {
                TimerNode next = head.next;
                if (head.rounds <= 0) {
                    head.task.run();
                    executed++;
                } else {
                    remaining = new TimerNode(head.rounds - 1, head.task, remaining);
                }
                head = next;
            }
            buckets[slot] = remaining;
            return executed;
        }
    }

    public static SchedulerInspection inspectScheduledExecutor() {
        ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(1);
        try {
            executor.setRemoveOnCancelPolicy(true);
            var f1 = executor.schedule(() -> {}, 60, TimeUnit.SECONDS);
            var f2 = executor.schedule(() -> {}, 120, TimeUnit.SECONDS);
            String queueClass = executor.getQueue().getClass().getName();
            int sizeBeforeCancel = executor.getQueue().size();
            f1.cancel(false);
            f2.cancel(false);
            return new SchedulerInspection(queueClass, sizeBeforeCancel, executor.getRemoveOnCancelPolicy());
        } finally {
            executor.shutdownNow();
        }
    }

    public static BenchmarkReport compareHeapVsTimingWheel(int timerCount) {
        long t0 = System.nanoTime();
        PriorityQueue<Integer> pq = new PriorityQueue<>(timerCount);
        for (int i = 0; i < timerCount; i++) {
            pq.offer((i * 37) % 1024 + 1);
        }
        long consumed = 0;
        while (!pq.isEmpty()) {
            consumed += pq.poll();
        }
        long pqUs = (System.nanoTime() - t0) / 1_000;

        t0 = System.nanoTime();
        MiniTimingWheel wheel = new MiniTimingWheel(1024);
        int[] counter = {0};
        Runnable noop = () -> counter[0]++;
        for (int i = 0; i < timerCount; i++) {
            wheel.schedule((i * 37) % 1024 + 1, noop);
        }
        for (int tick = 0; tick <= 1025; tick++) {
            wheel.advanceOneTick();
        }
        long wheelUs = (System.nanoTime() - t0) / 1_000;

        if (consumed == 0 || counter[0] != timerCount) {
            throw new IllegalStateException("Unexpected timer execution count: " + counter[0]);
        }
        return new BenchmarkReport(timerCount, pqUs, wheelUs);
    }
}
