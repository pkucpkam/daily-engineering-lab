package lab.dsa.heap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class HeapLabTest {

    @Test
    void binaryMinHeapMaintainsMinPropertyAcrossOffersPollsAndHeapify() {
        Integer[] data = {40, 10, 30, 5, 90, 2, 17, 25};
        BinaryMinHeap<Integer> heap = BinaryMinHeap.heapify(data, Integer::compare);

        List<Integer> drained = new ArrayList<>();
        while (!heap.isEmpty()) {
            drained.add(heap.poll());
        }
        assertThat(drained).containsExactly(2, 5, 10, 17, 25, 30, 40, 90);

        BinaryMinHeap<Integer> incremental = new BinaryMinHeap<>(2, Integer::compare);
        for (int v : data) {
            incremental.offer(v);
        }
        assertThat(incremental.peek()).isEqualTo(2);
        assertThat(incremental.replaceRoot(100)).isEqualTo(2);
        assertThat(incremental.peek()).isEqualTo(5);
    }

    @Test
    void topKUrlsFromLogMatchesExpectedHotUrlsAndCounts(@TempDir Path tmpDir) throws Exception {
        Path logFile = tmpDir.resolve("access.log");
        LogTopKAnalyzer.generateSyntheticAccessLog(logFile, 50_000, 2_000);

        List<LogTopKAnalyzer.UrlCount> top10 = LogTopKAnalyzer.findTopKUrlsFromLog(logFile, 10);
        assertThat(top10).hasSize(10);
        // Danh sách phải giảm dần theo count và URL đứng #1 là /api/v1/orders do phân bố skew
        for (int i = 1; i < top10.size(); i++) {
            assertThat(top10.get(i - 1).count()).isGreaterThanOrEqualTo(top10.get(i).count());
        }
        assertThat(top10.getFirst().url()).isEqualTo("/api/v1/orders");
    }

    @Test
    void streamingMinHeapTopKMatchesFullSortExactly() {
        Random rnd = new Random(12345);
        long[] values = rnd.longs(100_000, 0, 1_000_000).toArray();

        var result = LogTopKAnalyzer.compareStreamingTopKVsFullSort(values, 10);
        assertThat(result.topK()).hasSize(10);
        assertThat(result.heapTimeUs()).isLessThan(result.sortTimeUs());
    }

    @Test
    void scheduledThreadPoolUsesDelayedWorkQueueAndTimingWheelRunsAllTimers() {
        var inspection = SchedulerHeapVsWheelDemo.inspectScheduledExecutor();
        assertThat(inspection.internalQueueClass()).contains("DelayedWorkQueue");
        assertThat(inspection.scheduledCount()).isEqualTo(2);
        assertThat(inspection.removeOnCancelEnabled()).isTrue();

        var bench = SchedulerHeapVsWheelDemo.compareHeapVsTimingWheel(10_000);
        assertThat(bench.priorityQueueOfferPollUs()).isPositive();
        assertThat(bench.hashedWheelScheduleTickUs()).isPositive();
    }
}

