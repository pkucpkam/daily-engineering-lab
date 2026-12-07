package lab.dsa.heap;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Thực nghiệm Top-K trên hai tình huống thực tế:
 * 1) Tìm Top-10 URL từ file log 1.000.000 dòng (đọc streaming không nạp cả file vào RAM).
 * 2) Tìm Top-10 request latency lớn nhất trên stream 1.000.000 mẫu chỉ giữ đúng K=10 phần tử trong RAM.
 */
public final class LogTopKAnalyzer {

    public record UrlCount(String url, long count) implements Comparable<UrlCount> {
        @Override
        public int compareTo(UrlCount other) {
            int cmp = Long.compare(this.count, other.count);
            return cmp != 0 ? cmp : other.url.compareTo(this.url);
        }
    }

    public record StreamTopKResult(List<Long> topK, long heapTimeUs, long sortTimeUs) {
    }

    /**
     * Sinh file log giả lập dạng "timestamp\tmethod\turl\tlatency_ms" gồm {@code lineCount} dòng.
     */
    public static void generateSyntheticAccessLog(Path targetFile, int lineCount, int distinctUrls) throws IOException {
        Random rnd = new Random(20261128L);
        String[] hotUrls = {
                "/api/v1/orders",
                "/api/v1/payments/checkout",
                "/api/v1/catalog/search",
                "/api/v1/auth/token",
                "/api/v1/users/profile",
                "/api/v1/cart",
                "/api/v1/inventory/stock",
                "/api/v1/promotions/active",
                "/api/v1/shipping/quote",
                "/api/v1/notifications/unread"
        };

        try (BufferedWriter writer = Files.newBufferedWriter(targetFile, StandardCharsets.UTF_8)) {
            for (int i = 0; i < lineCount; i++) {
                String url;
                int p = rnd.nextInt(100);
                if (p < 55) {
                    // Tạo phân bố lệch (heavy hitters): 10 URL nóng chiếm 55% traffic
                    int hotIdx = (int) Math.min(hotUrls.length - 1, Math.floor(Math.pow(rnd.nextDouble(), 1.8) * hotUrls.length));
                    url = hotUrls[hotIdx];
                } else {
                    int tailId = rnd.nextInt(Math.max(1, distinctUrls - hotUrls.length));
                    url = "/api/v1/items/" + tailId;
                }
                int latencyMs = (p < 5) ? (200 + rnd.nextInt(4_800)) : (5 + rnd.nextInt(80));
                writer.write("2026-11-28T10:00:00Z\tGET\t");
                writer.write(url);
                writer.write('\t');
                writer.write(Integer.toString(latencyMs));
                writer.newLine();
            }
        }
    }

    /**
     * Streaming đếm URL theo dòng và rút Top-K bằng BinaryMinHeap kích thước K (O(U log K)).
     */
    public static List<UrlCount> findTopKUrlsFromLog(Path logFile, int k) throws IOException {
        if (k <= 0) {
            return List.of();
        }
        Map<String, Long> freq = new HashMap<>(16_384);
        try (BufferedReader reader = Files.newBufferedReader(logFile, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                int secondTab = line.indexOf('\t', line.indexOf('\t') + 1);
                int thirdTab = line.indexOf('\t', secondTab + 1);
                if (secondTab >= 0 && thirdTab > secondTab) {
                    String url = line.substring(secondTab + 1, thirdTab);
                    freq.merge(url, 1L, Long::sum);
                }
            }
        }

        BinaryMinHeap<UrlCount> minHeap = new BinaryMinHeap<>(k, Comparator.naturalOrder());
        for (Map.Entry<String, Long> entry : freq.entrySet()) {
            UrlCount candidate = new UrlCount(entry.getKey(), entry.getValue());
            if (minHeap.size() < k) {
                minHeap.offer(candidate);
            } else if (candidate.compareTo(minHeap.peek()) > 0) {
                minHeap.replaceRoot(candidate);
            }
        }

        List<UrlCount> result = new ArrayList<>(minHeap.size());
        while (!minHeap.isEmpty()) {
            result.add(minHeap.poll());
        }
        result.sort(Comparator.reverseOrder());
        return result;
    }

    /**
     * So sánh tìm Top-K giá trị lớn nhất trên stream N số giữa:
     * - Min-Heap kích thước K: O(N log K) thời gian, O(K) RAM
     * - Sort toàn bộ mảng: O(N log N) thời gian, O(N) RAM.
     */
    public static StreamTopKResult compareStreamingTopKVsFullSort(long[] streamValues, int k) {
        long t0 = System.nanoTime();
        BinaryMinHeap<Long> minHeap = new BinaryMinHeap<>(k, Long::compare);
        for (long val : streamValues) {
            if (minHeap.size() < k) {
                minHeap.offer(val);
            } else if (val > minHeap.peek()) {
                minHeap.replaceRoot(val);
            }
        }
        List<Long> heapTop = new ArrayList<>(k);
        while (!minHeap.isEmpty()) {
            heapTop.add(minHeap.poll());
        }
        heapTop.sort(Comparator.reverseOrder());
        long heapUs = (System.nanoTime() - t0) / 1_000;

        t0 = System.nanoTime();
        long[] copy = streamValues.clone();
        java.util.Arrays.sort(copy);
        List<Long> sortTop = new ArrayList<>(k);
        for (int i = copy.length - 1; i >= Math.max(0, copy.length - k); i--) {
            sortTop.add(copy[i]);
        }
        long sortUs = (System.nanoTime() - t0) / 1_000;

        if (!heapTop.equals(sortTop)) {
            throw new IllegalStateException("Top-K mismatch between Min-Heap and Sort!");
        }
        return new StreamTopKResult(heapTop, heapUs, sortUs);
    }
}

