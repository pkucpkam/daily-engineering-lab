package lab.dsa.heap;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

/**
 * Runner thực nghiệm cho DSA-04:
 * 1) Kiểm chứng BinaryMinHeap + Floyd heapify O(N)
 * 2) Tìm Top-10 URL từ file log 1.000.000 dòng (streaming) + Top-10 latency trên stream 1.000.000 số
 * 3) Kiểm tra DelayedWorkQueue của ScheduledThreadPoolExecutor & so sánh PriorityQueue vs Timing Wheel.
 */
public final class HeapLabRunner {

    public static void main(String[] args) throws Exception {
        System.out.println("=== [1] BinaryMinHeap & Floyd Heapify O(N) ===");
        Integer[] raw = {45, 12, 88, 3, 27, 19, 64, 1, 9};
        BinaryMinHeap<Integer> heap = BinaryMinHeap.heapify(raw, Integer::compare);
        System.out.print("Sorted poll order: ");
        while (!heap.isEmpty()) {
            System.out.print(heap.poll() + (heap.isEmpty() ? "" : " -> "));
        }
        System.out.println();

        System.out.println("\n=== [2A] Top-10 URL tu file log 1.000.000 dong (streaming BufferedReader) ===");
        Path tempLog = Files.createTempFile("dsa04-access-1m-", ".log");
        try {
            long genStart = System.nanoTime();
            LogTopKAnalyzer.generateSyntheticAccessLog(tempLog, 1_000_000, 10_000);
            long genMs = (System.nanoTime() - genStart) / 1_000_000;
            long fileSizeMb = Files.size(tempLog) / (1024 * 1024);

            long analyzeStart = System.nanoTime();
            var topUrls = LogTopKAnalyzer.findTopKUrlsFromLog(tempLog, 10);
            long analyzeMs = (System.nanoTime() - analyzeStart) / 1_000_000;

            System.out.printf("Generated 1.000.000 lines (~%d MB) in %d ms | Top-10 analysis in %d ms:%n",
                    fileSizeMb, genMs, analyzeMs);
            for (int i = 0; i < topUrls.size(); i++) {
                var u = topUrls.get(i);
                System.out.printf("  #%2d %-32s -> %,d hits%n", i + 1, u.url(), u.count());
            }
        } finally {
            Files.deleteIfExists(tempLog);
        }

        System.out.println("\n=== [2B] Top-10 gia tri lon nhat tren stream 1.000.000 mau: Min-Heap O(N log K) vs Sort O(N log N) ===");
        Random rnd = new Random(99);
        long[] latencies = new long[1_000_000];
        for (int i = 0; i < latencies.length; i++) {
            latencies[i] = rnd.nextLong(1, 50_000_000L);
        }
        var streamCmp = LogTopKAnalyzer.compareStreamingTopKVsFullSort(latencies, 10);
        System.out.printf("Min-Heap (RAM = 10 items): %,d us (%.2f ms) | Full Arrays.sort (RAM = 1M items): %,d us (%.2f ms)%n",
                streamCmp.heapTimeUs(), streamCmp.heapTimeUs() / 1000.0,
                streamCmp.sortTimeUs(), streamCmp.sortTimeUs() / 1000.0);

        System.out.println("\n=== [3] ScheduledThreadPoolExecutor & Min-Heap vs Timing Wheel (100.000 timers) ===");
        var inspection = SchedulerHeapVsWheelDemo.inspectScheduledExecutor();
        System.out.printf("ScheduledThreadPoolExecutor queue: %s | queued=%d | removeOnCancel=%s%n",
                inspection.internalQueueClass(), inspection.scheduledCount(), inspection.removeOnCancelEnabled());

        var bench = SchedulerHeapVsWheelDemo.compareHeapVsTimingWheel(100_000);
        System.out.printf("100.000 timers -> PriorityQueue (O(log N)): %,d us (%.2f ms) | TimingWheel (O(1)): %,d us (%.2f ms)%n",
                bench.priorityQueueOfferPollUs(), bench.priorityQueueOfferPollUs() / 1000.0,
                bench.hashedWheelScheduleTickUs(), bench.hashedWheelScheduleTickUs() / 1000.0);
    }
}

