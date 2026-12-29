package lab.security.audit;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.OptionalLong;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Nhật ký chỉ ghi thêm. Mỗi dòng mang mã của dòng trước, nên sửa một dòng làm gãy mọi dòng sau. */
public final class AuditLog {
    public record Entry(long sequence, Instant at, String actor, String action, String target, String previousMac, String mac) {}

    private static final String GENESIS = "0".repeat(64);
    private final SecretKeySpec key;
    private final List<Entry> entries = new ArrayList<>();

    public AuditLog(byte[] key) {
        this.key = new SecretKeySpec(key, "HmacSHA256");
    }

    public Entry append(Instant at, String actor, String action, String target) {
        String previousMac = entries.isEmpty() ? GENESIS : entries.getLast().mac();
        long sequence = entries.size() + 1L;
        Entry entry = new Entry(sequence, at, actor, action, target, previousMac,
                mac(sequence, at, actor, action, target, previousMac));
        entries.add(entry);
        return entry;
    }

    /** Vị trí hỏng đầu tiên, hoặc rỗng nếu chuỗi còn nguyên. */
    public OptionalLong firstBroken(List<Entry> stored) {
        String previousMac = GENESIS;
        long expected = 1;
        for (Entry entry : stored) {
            boolean valid = entry.sequence() == expected && entry.previousMac().equals(previousMac)
                    && entry.mac().equals(mac(entry.sequence(), entry.at(), entry.actor(), entry.action(), entry.target(), previousMac));
            if (!valid) {
                return OptionalLong.of(expected);
            }
            previousMac = entry.mac();
            expected++;
        }
        return OptionalLong.empty();
    }

    public List<Entry> entries() {
        return List.copyOf(entries);
    }

    private String mac(long sequence, Instant at, String... fields) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            mac.update(ByteBuffer.allocate(20).putLong(sequence).putLong(at.getEpochSecond()).putInt(at.getNano()).array());
            for (String field : fields) {
                byte[] bytes = field.getBytes(StandardCharsets.UTF_8);
                // Ghi độ dài trước: nếu không, ("ab","c") và ("a","bc") cho cùng một mã.
                mac.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
                mac.update(bytes);
            }
            return HexFormat.of().formatHex(mac.doFinal());
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
