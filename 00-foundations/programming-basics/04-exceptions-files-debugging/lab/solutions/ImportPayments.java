import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Đọc file thanh toán, dòng hỏng thì báo rõ dòng nào. Chạy: java ImportPayments.java */
public class ImportPayments {
    record Payment(String customer, long amount) {}

    record Result(List<Payment> payments, List<String> errors) {}

    /** "An;50000" thành Payment. Sai thì ném IllegalArgumentException có câu giải thích. */
    static Payment parse(String line) {
        String[] parts = line.split(";");
        if (parts.length != 2) {
            throw new IllegalArgumentException("cần 2 cột, có " + parts.length);
        }
        long amount;
        try {
            amount = Long.parseLong(parts[1].trim());
        } catch (NumberFormatException e) {
            // Giữ e làm nguyên nhân: mất nó là mất chỗ hỏng thật.
            throw new IllegalArgumentException("số tiền không hợp lệ: " + parts[1], e);
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("số tiền phải lớn hơn 0");
        }
        return new Payment(parts[0].trim(), amount);
    }

    /** Đọc hết file. Dòng hỏng đi vào errors dạng "dòng 3: ..."; dòng trống bỏ qua. */
    static Result read(Path file) throws IOException {
        List<Payment> payments = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file)) {
            int number = 0;
            String line;
            while ((line = reader.readLine()) != null) {
                number++;
                if (line.isBlank()) {
                    continue;
                }
                try {
                    payments.add(parse(line));
                } catch (IllegalArgumentException e) {
                    errors.add("dòng " + number + ": " + e.getMessage());
                }
            }
        }
        return new Result(payments, errors);
    }

    public static void main(String[] args) throws IOException {
        Path file = Files.createTempFile("payments", ".csv");
        Files.writeString(file, "An;50000\nBình;abc\n\nChi\nDũng;-1\nEm; 7000\n");
        try {
            Result result = read(file);
            check("hai dòng tốt", result.payments(), List.of(new Payment("An", 50_000), new Payment("Em", 7_000)));
            check("ba dòng hỏng", result.errors().size(), 3);
            check("chỉ đúng số dòng", result.errors().stream().map(e -> e.split(":")[0]).toList(), List.of("dòng 2", "dòng 4", "dòng 5"));
        } finally {
            Files.delete(file);
        }
        check("giữ nguyên nhân gốc", causeOf("Bình;abc"), "NumberFormatException");
        check("file không có thì ném, không trả danh sách rỗng", missingFile(), "NoSuchFileException");
        System.out.println(passed + "/" + total);
    }

    static String causeOf(String line) {
        try {
            parse(line);
            return "không lỗi";
        } catch (IllegalArgumentException e) {
            return e.getCause() == null ? "mất nguyên nhân" : e.getCause().getClass().getSimpleName();
        }
    }

    static String missingFile() {
        try {
            read(Path.of("khong-co-file-nay.csv"));
            return "không lỗi";
        } catch (NoSuchFileException e) {
            return "NoSuchFileException";
        } catch (IOException e) {
            return e.getClass().getSimpleName();
        }
    }

    static int passed;
    static int total;

    /** So kết quả của bạn với kết quả đúng. Không cần hiểu hàm này trong buổi đầu. */
    static void check(String name, Object actual, Object expected) {
        total++;
        boolean ok = java.util.Objects.equals(actual, expected);
        if (ok) passed++;
        System.out.println((ok ? "OK    " : "SAI   ") + name + (ok ? "" : "  -> bạn ra " + actual + ", đúng là " + expected));
    }
}
