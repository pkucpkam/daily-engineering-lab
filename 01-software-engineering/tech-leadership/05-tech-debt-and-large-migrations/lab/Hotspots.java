import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** File vừa lớn vừa hay bị sửa. Chạy: java Hotspots.java <repo> [đuôi file] [từ ngày] */
public class Hotspots {
    record Hotspot(String file, int changes, long lines) {
        long score() {
            return changes * lines;
        }
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        Path repo = Path.of(args.length > 0 ? args[0] : ".");
        String suffix = args.length > 1 ? args[1] : ".java";
        String since = args.length > 2 ? args[2] : "12 months ago";

        Map<String, Integer> changes = new HashMap<>();
        // Gọi git thẳng, không qua shell: tham số không bị diễn giải lại.
        Process git = new ProcessBuilder("git", "-c", "core.quotepath=off", "log", "--no-merges", "--since=" + since,
                "--name-only", "--relative", "--pretty=format:").directory(repo.toFile()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(git.getInputStream(), StandardCharsets.UTF_8))) {
            String file;
            while ((file = reader.readLine()) != null) {
                if (file.endsWith(suffix)) changes.merge(file, 1, Integer::sum);
            }
        }
        if (git.waitFor() != 0) throw new IOException("git log thất bại");

        List<Hotspot> hotspots = changes.entrySet().stream()
                .filter(entry -> Files.isRegularFile(repo.resolve(entry.getKey())))
                .map(entry -> new Hotspot(entry.getKey(), entry.getValue(), countLines(repo.resolve(entry.getKey()))))
                .sorted((a, b) -> Long.compare(b.score(), a.score()))
                .toList();
        System.out.println("số lần sửa x số dòng = điểm   file");
        hotspots.stream().limit(10).forEach(h -> System.out.printf("%4d x %5d = %7d   %s%n", h.changes(), h.lines(), h.score(), h.file()));

        int allChanges = hotspots.stream().mapToInt(Hotspot::changes).sum();
        int top = Math.max(1, hotspots.size() / 10);
        int topChanges = hotspots.stream().mapToInt(Hotspot::changes).boxed().sorted((a, b) -> b - a).limit(top).mapToInt(Integer::intValue).sum();
        if (allChanges > 0) System.out.printf("%d file; 10%% file hay sửa nhất chiếm %d%% số lần sửa%n", hotspots.size(), 100 * topChanges / allChanges);
    }

    static long countLines(Path file) {
        try (var lines = Files.lines(file, StandardCharsets.ISO_8859_1)) {
            return lines.count();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
