package lab.dsa.sorting;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

/**
 * Runner thực nghiệm cho DSA-07:
 * 1) TimSort stability + Dual-Pivot Quicksort vs TimSort trên 300.000 phần tử (ngẫu nhiên vs gần sorted)
 * 2) Binary Search variants (lowerBound, upperBound, Binary Search on Answer)
 * 3) External K-Way Merge Sort trên file 300.000 dòng chỉ dùng buffer chunk 25.000 dòng trong RAM.
 */
public final class SortSearchLabRunner {

    public static void main(String[] args) throws Exception {
        System.out.println("=== [1] TimSort Stability & Benchmark (300.000 items, sau warmup) ===");
        var tasks = List.of(
                new StabilityAndSortDemo.TaskItem(101, "LOW", 1),
                new StabilityAndSortDemo.TaskItem(102, "HIGH", 2),
                new StabilityAndSortDemo.TaskItem(103, "LOW", 3),
                new StabilityAndSortDemo.TaskItem(104, "HIGH", 4)
        );
        var stableSorted = StabilityAndSortDemo.sortByPriorityPreservingCreationOrder(tasks);
        System.out.println("Stable sort by priority (giữ nguyên createdOrder 2->4 và 1->3): " + stableSorted);

        StabilityAndSortDemo.benchmarkDualPivotVsTimSort(50_000); // Warmup JIT
        var bench = StabilityAndSortDemo.benchmarkDualPivotVsTimSort(300_000);
        System.out.printf("Random 300k        -> Dual-Pivot Quicksort (int[]): %3d ms | TimSort (Integer[]): %3d ms%n",
                bench.randomPrimitivesMs(), bench.randomObjectsTimSortMs());
        System.out.printf("Nearly-sorted 300k -> Dual-Pivot Quicksort (int[]): %3d ms | TimSort (Integer[]): %3d ms%n%n",
                bench.nearlySortedPrimitivesMs(), bench.nearlySortedObjectsTimSortMs());

        System.out.println("=== [2] Binary Search Variants ===");
        int[] dupes = {10, 20, 20, 20, 35, 50};
        System.out.printf("Array [10,20,20,20,35,50] target=20 -> lowerBound=%d, upperBound=%d, count=%d%n",
                BinarySearchVariants.lowerBound(dupes, 20),
                BinarySearchVariants.upperBound(dupes, 20),
                BinarySearchVariants.countOccurrences(dupes, 20));
        int[] weights = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
        System.out.printf("Binary Search on Answer (weights 1..10 trong 5 batches) -> minCapacity=%d%n%n",
                BinarySearchVariants.minBatchCapacityForDeadline(weights, 5));

        System.out.println("=== [3] External K-Way Merge Sort (300.000 dong, chi giu toi da 25.000 dong trong RAM) ===");
        Path workDir = Files.createTempDirectory("dsa07-extsort-");
        Path inputFile = workDir.resolve("unsorted.txt");
        Path outputFile = workDir.resolve("sorted.txt");
        try {
            Random rnd = new Random(2026);
            try (BufferedWriter w = Files.newBufferedWriter(inputFile, StandardCharsets.UTF_8)) {
                for (int i = 0; i < 300_000; i++) {
                    w.write(Long.toString(rnd.nextLong(1, 10_000_000L)));
                    w.newLine();
                }
            }
            var stats = ExternalMergeSorter.sortLongFile(inputFile, outputFile, workDir, 25_000);
            boolean sorted = verifySortedFile(outputFile, 300_000);
            System.out.printf("Sorted %,d records across %d chunks (maxInMemory=%,d) in %d ms | verifiedSorted=%s%n",
                    stats.totalRecords(), stats.chunkCount(), stats.maxRecordsInMemory(), stats.elapsedMs(), sorted);
        } finally {
            Files.deleteIfExists(inputFile);
            Files.deleteIfExists(outputFile);
            Files.deleteIfExists(workDir);
        }
    }

    private static boolean verifySortedFile(Path file, long expectedLines) throws Exception {
        long prev = Long.MIN_VALUE;
        long count = 0;
        try (BufferedReader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = r.readLine()) != null) {
                long cur = Long.parseLong(line);
                if (cur < prev) {
                    return false;
                }
                prev = cur;
                count++;
            }
        }
        return count == expectedLines;
    }
}

