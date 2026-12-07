package lab.dsa.sorting;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;

/**
 * External K-Way Merge Sort cho file số nguyên (mỗi dòng 1 số long) lớn hơn RAM:
 * - Phase 1 (Run Generation): Đọc từng chunk tối đa {@code maxRecordsInMemory} dòng, sort trong RAM,
 *   ghi ra các file run tạm trên đĩa.
 * - Phase 2 (K-Way Merge): Mở K run files cùng lúc bằng BufferedReader và trộn qua Min-Heap
 *   kích thước K (chỉ giữ đúng 1 dòng đầu của mỗi chunk trong heap!).
 */
public final class ExternalMergeSorter {

    public record ExternalSortStats(
            long totalRecords,
            int chunkCount,
            int maxRecordsInMemory,
            long elapsedMs) {
    }

    private static final class ChunkCursor implements Comparable<ChunkCursor> {
        final BufferedReader reader;
        long currentValue;

        ChunkCursor(BufferedReader reader, long currentValue) {
            this.reader = reader;
            this.currentValue = currentValue;
        }

        @Override
        public int compareTo(ChunkCursor other) {
            return Long.compare(this.currentValue, other.currentValue);
        }
    }

    private ExternalMergeSorter() {
    }

    public static ExternalSortStats sortLongFile(
            Path inputFile,
            Path outputFile,
            Path tempDir,
            int maxRecordsInMemory) throws IOException {
        if (maxRecordsInMemory < 1) {
            throw new IllegalArgumentException("maxRecordsInMemory must be >= 1");
        }
        long startNs = System.nanoTime();
        List<Path> chunkFiles = new ArrayList<>();
        long totalRecords = 0;

        try {
            // Phase 1: Đọc từng chunk vừa RAM, sort bằng Dual-Pivot Quicksort trên primitive long[], ghi ra đĩa
            long[] buffer = new long[maxRecordsInMemory];
            int count = 0;
            try (BufferedReader reader = Files.newBufferedReader(inputFile, StandardCharsets.UTF_8)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isBlank()) {
                        continue;
                    }
                    buffer[count++] = Long.parseLong(line.trim());
                    totalRecords++;
                    if (count == maxRecordsInMemory) {
                        chunkFiles.add(writeSortedChunk(tempDir, chunkFiles.size(), buffer, count));
                        count = 0;
                    }
                }
            }
            if (count > 0) {
                chunkFiles.add(writeSortedChunk(tempDir, chunkFiles.size(), buffer, count));
            }

            // Phase 2: Trộn K chunk files bằng Min-Heap kích thước K
            mergeSortedChunks(chunkFiles, outputFile);
            long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;
            return new ExternalSortStats(totalRecords, chunkFiles.size(), maxRecordsInMemory, elapsedMs);
        } finally {
            for (Path chunk : chunkFiles) {
                Files.deleteIfExists(chunk);
            }
        }
    }

    private static Path writeSortedChunk(Path tempDir, int chunkIdx, long[] buffer, int length) throws IOException {
        Arrays.sort(buffer, 0, length); // Dual-Pivot Quicksort in-place trên primitive long[]
        Path chunkFile = Files.createTempFile(tempDir, "sort-chunk-" + chunkIdx + "-", ".tmp");
        try (BufferedWriter writer = Files.newBufferedWriter(chunkFile, StandardCharsets.UTF_8)) {
            for (int i = 0; i < length; i++) {
                writer.write(Long.toString(buffer[i]));
                writer.newLine();
            }
        }
        return chunkFile;
    }

    private static void mergeSortedChunks(List<Path> chunkFiles, Path outputFile) throws IOException {
        if (chunkFiles.isEmpty()) {
            Files.writeString(outputFile, "", StandardCharsets.UTF_8);
            return;
        }
        List<BufferedReader> openedReaders = new ArrayList<>(chunkFiles.size());
        PriorityQueue<ChunkCursor> minHeap = new PriorityQueue<>(chunkFiles.size());

        try (BufferedWriter writer = Files.newBufferedWriter(outputFile, StandardCharsets.UTF_8)) {
            for (Path chunk : chunkFiles) {
                BufferedReader r = Files.newBufferedReader(chunk, StandardCharsets.UTF_8);
                openedReaders.add(r);
                String firstLine = r.readLine();
                if (firstLine != null) {
                    minHeap.offer(new ChunkCursor(r, Long.parseLong(firstLine)));
                }
            }

            while (!minHeap.isEmpty()) {
                ChunkCursor smallest = minHeap.poll();
                writer.write(Long.toString(smallest.currentValue));
                writer.newLine();

                String nextLine = smallest.reader.readLine();
                if (nextLine != null) {
                    smallest.currentValue = Long.parseLong(nextLine);
                    minHeap.offer(smallest);
                }
            }
        } finally {
            for (BufferedReader r : openedReaders) {
                try {
                    r.close();
                } catch (IOException ignored) {
                }
            }
        }
    }
}

