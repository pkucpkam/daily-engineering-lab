package lab.dsa.sorting;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class SortSearchLabTest {

    @Test
    void binarySearchVariantsHandleDuplicatesBoundariesAndAnswerSpace() {
        int[] sorted = {5, 10, 10, 10, 25, 40};
        assertThat(BinarySearchVariants.lowerBound(sorted, 10)).isEqualTo(1);
        assertThat(BinarySearchVariants.upperBound(sorted, 10)).isEqualTo(4);
        assertThat(BinarySearchVariants.countOccurrences(sorted, 10)).isEqualTo(3);

        assertThat(BinarySearchVariants.lowerBound(sorted, 1)).isEqualTo(0);
        assertThat(BinarySearchVariants.lowerBound(sorted, 999)).isEqualTo(sorted.length);
        assertThat(BinarySearchVariants.countOccurrences(sorted, 15)).isEqualTo(0);

        int[] weights = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
        assertThat(BinarySearchVariants.minBatchCapacityForDeadline(weights, 5)).isEqualTo(15);
    }

    @Test
    void timSortPreservesRelativeOrderOfEqualKeys() {
        var input = List.of(
                new StabilityAndSortDemo.TaskItem(1, "LOW", 1),
                new StabilityAndSortDemo.TaskItem(2, "HIGH", 2),
                new StabilityAndSortDemo.TaskItem(3, "LOW", 3),
                new StabilityAndSortDemo.TaskItem(4, "HIGH", 4)
        );
        var sorted = StabilityAndSortDemo.sortByPriorityPreservingCreationOrder(input);
        assertThat(sorted).extracting(StabilityAndSortDemo.TaskItem::id).containsExactly(2, 4, 1, 3);
    }

    @Test
    void externalMergeSorterSortsFileLargerThanChunkBufferAndCleansTempFiles(@TempDir Path tempDir) throws Exception {
        Path input = tempDir.resolve("input.txt");
        Path output = tempDir.resolve("output.txt");
        Path chunkDir = Files.createDirectory(tempDir.resolve("chunks"));

        int total = 100_000;
        Random rnd = new Random(77);
        try (BufferedWriter writer = Files.newBufferedWriter(input, StandardCharsets.UTF_8)) {
            for (int i = 0; i < total; i++) {
                writer.write(Long.toString(rnd.nextLong(-500_000, 500_000)));
                writer.newLine();
            }
        }

        var stats = ExternalMergeSorter.sortLongFile(input, output, chunkDir, 7_500);
        assertThat(stats.totalRecords()).isEqualTo(total);
        assertThat(stats.chunkCount()).isEqualTo(14); // ceil(100_000 / 7_500) = 14 chunks

        List<Long> actual = new ArrayList<>(total);
        try (BufferedReader reader = Files.newBufferedReader(output, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                actual.add(Long.parseLong(line));
            }
        }
        assertThat(actual).hasSize(total).isSorted();
        // Mọi file chunk tạm phải được dọn sạch
        try (var leftover = Files.list(chunkDir)) {
            assertThat(leftover.count()).isZero();
        }
    }
}

