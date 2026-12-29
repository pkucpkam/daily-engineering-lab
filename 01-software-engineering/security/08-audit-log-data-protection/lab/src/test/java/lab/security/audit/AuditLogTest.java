package lab.security.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lab.security.audit.AuditLog.Entry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuditLogTest {
    private static final Instant NOON = Instant.parse("2027-01-31T05:00:00Z");
    private AuditLog log;
    private List<Entry> stored;

    @BeforeEach
    void writeFiveEntries() {
        log = new AuditLog(new byte[32]);
        for (int n = 1; n <= 5; n++) {
            log.append(NOON.plusSeconds(n), "teller-7", "CHANGE_LIMIT", "account-" + n);
        }
        stored = new ArrayList<>(log.entries());
    }

    @Test
    void untouchedLogIsValid() {
        assertThat(log.firstBroken(stored)).isEmpty();
    }

    @Test
    void editingOneFieldIsFound() {
        Entry original = stored.get(2);
        stored.set(2, new Entry(original.sequence(), original.at(), "teller-9", original.action(), original.target(),
                original.previousMac(), original.mac()));
        assertThat(log.firstBroken(stored)).hasValue(3);
    }

    @Test
    void deletingInTheMiddleIsFound() {
        stored.remove(2);
        assertThat(log.firstBroken(stored)).hasValue(3);
    }

    @Test
    void rewritingWithAnotherKeyIsFound() {
        AuditLog forged = new AuditLog(new byte[] {1});
        stored.forEach(entry -> forged.append(entry.at(), "someone-else", entry.action(), entry.target()));
        assertThat(log.firstBroken(forged.entries())).hasValue(1);
    }

    /** Chuỗi mã không tự biết mình thiếu đuôi. Phải so với mốc cất ở nơi khác. */
    @Test
    void cuttingTheTailIsOnlyFoundWithAnExternalAnchor() {
        String anchoredMac = stored.getLast().mac();
        stored.removeLast();
        assertThat(log.firstBroken(stored)).isEmpty();
        assertThat(stored).noneMatch(entry -> entry.mac().equals(anchoredMac));
    }
}
