import java.io.IOException;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;
import java.util.stream.*;

/** Ba cách chunk, ba cách tìm, đo recall@k và MRR trên chính repo này. Không cần thư viện. */
public class RetrievalLab {
    record Chunk(String file, String text) {}
    record Question(String text, String expectedFile) {}

    // ---------- 1. Chunking ----------
    static List<Chunk> fixed(String file, String text, int size, int overlap) {
        List<Chunk> chunks = new ArrayList<>();
        for (int start = 0; start < text.length(); start += size - overlap)
            chunks.add(new Chunk(file, text.substring(start, Math.min(text.length(), start + size))));
        return chunks;
    }

    /** Cắt theo heading; phần dài thì cắt tiếp ở ranh giới đoạn văn. */
    static List<Chunk> byHeading(String file, String text, int maxSize, boolean withPath) {
        List<Chunk> chunks = new ArrayList<>();
        String title = text.lines().filter(l -> l.startsWith("# ")).findFirst().orElse(file).replace("# ", "");
        for (String section : text.split("(?m)(?=^#{2,3} )")) {
            String heading = section.lines().findFirst().orElse("").replaceAll("^#+ ", "");
            String prefix = withPath ? title + " > " + heading + "\n" : "";
            StringBuilder current = new StringBuilder();
            for (String paragraph : section.split("\n\n")) {
                if (current.length() > 0 && current.length() + paragraph.length() > maxSize) {
                    chunks.add(new Chunk(file, prefix + current));
                    current.setLength(0);
                }
                current.append(paragraph).append("\n\n");
            }
            if (!current.toString().isBlank()) chunks.add(new Chunk(file, prefix + current));
        }
        return chunks;
    }

    // ---------- 2. Tokenize ----------
    static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N}_.\\-]*");

    static List<String> words(String text) {
        return WORD.matcher(Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase()).results()
                .map(m -> m.group().replaceAll("[.\\-]+$", "")).toList();
    }

    /** Đặc trưng "mờ": cụm 3 ký tự, bỏ dấu. Đóng vai embedding rẻ tiền: khớp gần đúng, không hiểu nghĩa. */
    static List<String> trigrams(String text) {
        String plain = Normalizer.normalize(text.toLowerCase(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace('đ', 'd')
                .replaceAll("[^a-z0-9]+", " ");
        return IntStream.range(0, Math.max(0, plain.length() - 2)).mapToObj(i -> plain.substring(i, i + 3)).toList();
    }

    // ---------- 3. Chỉ mục ----------
    static class Index {
        final List<Map<String, Integer>> termCounts = new ArrayList<>();
        final Map<String, Integer> documentFrequency = new HashMap<>();
        final int[] lengths;
        final double[] norms;
        final double averageLength;

        Index(List<List<String>> documents) {
            lengths = new int[documents.size()];
            for (int i = 0; i < documents.size(); i++) {
                Map<String, Integer> counts = new HashMap<>();
                for (String term : documents.get(i)) counts.merge(term, 1, Integer::sum);
                counts.keySet().forEach(term -> documentFrequency.merge(term, 1, Integer::sum));
                termCounts.add(counts);
                lengths[i] = documents.get(i).size();
            }
            averageLength = Arrays.stream(lengths).average().orElse(1);
            norms = termCounts.stream().mapToDouble(counts -> Math.sqrt(counts.entrySet().stream()
                    .mapToDouble(e -> square(weight(e.getKey(), e.getValue()))).sum())).toArray();
        }

        double idf(String term) {
            int df = documentFrequency.getOrDefault(term, 0);
            return Math.log(1 + (lengths.length - df + 0.5) / (df + 0.5));
        }
        double weight(String term, int count) { return (1 + Math.log(count)) * idf(term); }
        static double square(double x) { return x * x; }

        List<Integer> bm25(List<String> query) {
            double k1 = 1.2, b = 0.75;
            return rank(doc -> new HashSet<>(query).stream().mapToDouble(term -> {
                int tf = termCounts.get(doc).getOrDefault(term, 0);
                return tf == 0 ? 0 : idf(term) * tf * (k1 + 1) / (tf + k1 * (1 - b + b * lengths[doc] / averageLength));
            }).sum());
        }

        List<Integer> cosine(List<String> query) {
            Map<String, Integer> counts = new HashMap<>();
            for (String term : query) counts.merge(term, 1, Integer::sum);
            return rank(doc -> counts.entrySet().stream().mapToDouble(e -> {
                int tf = termCounts.get(doc).getOrDefault(e.getKey(), 0);
                return tf == 0 ? 0 : weight(e.getKey(), e.getValue()) * weight(e.getKey(), tf);
            }).sum() / (norms[doc] + 1e-9));
        }

        List<Integer> rank(java.util.function.IntToDoubleFunction score) {
            double[] scores = IntStream.range(0, lengths.length).parallel().mapToDouble(score).toArray();
            return IntStream.range(0, scores.length).boxed().filter(i -> scores[i] > 0)
                    .sorted(Comparator.comparingDouble((Integer i) -> -scores[i])).limit(50).toList();
        }
    }

    /** Reciprocal rank fusion: cộng 1/(60 + hạng). */
    static List<Integer> fuse(List<Integer> a, List<Integer> b) {
        Map<Integer, Double> scores = new HashMap<>();
        for (List<Integer> ranking : List.of(a, b))
            for (int i = 0; i < ranking.size(); i++) scores.merge(ranking.get(i), 1.0 / (60 + i + 1), Double::sum);
        return scores.entrySet().stream().sorted(Map.Entry.<Integer, Double>comparingByValue().reversed()).map(Map.Entry::getKey).toList();
    }

    // ---------- 4. Đo ----------
    interface Search { List<Integer> run(String question); }

    static String evaluate(List<Chunk> chunks, List<Question> questions, Search search) {
        int hitsAt1 = 0, hitsAt5 = 0;
        double reciprocal = 0;
        for (Question q : questions) {
            List<String> files = search.run(q.text()).stream().map(i -> chunks.get(i).file()).distinct().toList();
            int rank = files.indexOf(q.expectedFile());
            if (rank == 0) hitsAt1++;
            if (rank >= 0 && rank < 5) hitsAt5++;
            if (rank >= 0) reciprocal += 1.0 / (rank + 1);
        }
        int n = questions.size();
        return String.format("recall@1=%.2f  recall@5=%.2f  MRR=%.2f", (double) hitsAt1 / n, (double) hitsAt5 / n, reciprocal / n);
    }

    public static void main(String[] args) throws IOException {
        Path root = Path.of(args[0]);
        Map<String, String> documents = new TreeMap<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path p : files.filter(p -> p.endsWith("README.md")).toList()) {
                String text = Files.readString(p);
                if (text.contains("status: draft")) documents.put(root.relativize(p).toString().replace('\\', '/'),
                        text.substring(text.indexOf("\n# ") + 1).replaceAll("(?s)## 🧭 Brief.*?\n---\n", ""));
            }
        }
        List<Question> questions = Files.readAllLines(Path.of(args[1])).stream().filter(l -> l.contains("|"))
                .map(l -> new Question(l.split("\\|")[0].trim(), l.split("\\|")[1].trim())).toList();
        for (Question q : questions) if (!documents.containsKey(q.expectedFile())) throw new IllegalArgumentException("Không có file: " + q.expectedFile());
        System.out.println(documents.size() + " tài liệu, " + questions.size() + " câu hỏi");

        Map<String, List<Chunk>> strategies = new LinkedHashMap<>();
        strategies.put("cả tài liệu", documents.entrySet().stream().map(e -> new Chunk(e.getKey(), e.getValue())).toList());
        strategies.put("cố định 200, không chồng", flat(documents, (f, t) -> fixed(f, t, 200, 0)));
        strategies.put("cố định 1000, chồng 150", flat(documents, (f, t) -> fixed(f, t, 1000, 150)));
        strategies.put("theo heading", flat(documents, (f, t) -> byHeading(f, t, 1500, false)));
        strategies.put("theo heading + đường dẫn", flat(documents, (f, t) -> byHeading(f, t, 1500, true)));

        for (var strategy : strategies.entrySet()) {
            List<Chunk> chunks = strategy.getValue();
            Index wordIndex = new Index(chunks.stream().map(c -> words(c.text())).toList());
            Index fuzzyIndex = new Index(chunks.stream().map(c -> trigrams(c.text())).toList());
            System.out.printf("%n%s: %d chunk%n", strategy.getKey(), chunks.size());
            System.out.println("  BM25    " + evaluate(chunks, questions, q -> wordIndex.bm25(words(q))));
            System.out.println("  mờ      " + evaluate(chunks, questions, q -> fuzzyIndex.cosine(trigrams(q))));
            System.out.println("  RRF     " + evaluate(chunks, questions, q -> fuse(wordIndex.bm25(words(q)), fuzzyIndex.cosine(trigrams(q)))));
        }
    }

    static List<Chunk> flat(Map<String, String> documents, java.util.function.BiFunction<String, String, List<Chunk>> chunker) {
        return documents.entrySet().stream().flatMap(e -> chunker.apply(e.getKey(), e.getValue()).stream()).toList();
    }
}
