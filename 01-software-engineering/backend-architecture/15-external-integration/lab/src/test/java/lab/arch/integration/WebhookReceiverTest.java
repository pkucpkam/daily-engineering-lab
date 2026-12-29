package lab.arch.integration;

import static lab.arch.integration.WebhookReceiver.Result.ACCEPTED;
import static lab.arch.integration.WebhookReceiver.Result.BAD_SIGNATURE;
import static lab.arch.integration.WebhookReceiver.Result.DUPLICATE;
import static lab.arch.integration.WebhookReceiver.Result.TOO_OLD;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class WebhookReceiverTest {
    private static final byte[] SECRET = "lab-only-secret".getBytes(StandardCharsets.UTF_8);
    private static final Instant NOW = Instant.parse("2027-08-02T03:00:00Z");
    private static final byte[] BODY = "{\"orderId\":42, \"amount\":500000}".getBytes(StandardCharsets.UTF_8);
    private final WebhookReceiver receiver = new WebhookReceiver(SECRET, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void sameEventIsProcessedOnce() {
        String signature = WebhookReceiver.sign(SECRET, "evt-1", NOW.getEpochSecond(), BODY);
        assertThat(receiver.receive("evt-1", NOW.getEpochSecond(), signature, BODY)).isEqualTo(ACCEPTED);
        assertThat(receiver.receive("evt-1", NOW.getEpochSecond(), signature, BODY)).isEqualTo(DUPLICATE);
        assertThat(receiver.processedCount()).isEqualTo(1);
    }

    /** Parse JSON rồi ghi lại chỉ làm mất một dấu cách, nhưng chữ ký đã sai. */
    @Test
    void reserializedBodyBreaksTheSignature() {
        String signature = WebhookReceiver.sign(SECRET, "evt-1", NOW.getEpochSecond(), BODY);
        byte[] reserialized = "{\"orderId\":42,\"amount\":500000}".getBytes(StandardCharsets.UTF_8);
        assertThat(receiver.receive("evt-1", NOW.getEpochSecond(), signature, reserialized)).isEqualTo(BAD_SIGNATURE);
    }

    @Test
    void replayedOldRequestIsRejected() {
        long tenMinutesAgo = NOW.minusSeconds(600).getEpochSecond();
        String signature = WebhookReceiver.sign(SECRET, "evt-1", tenMinutesAgo, BODY);
        assertThat(receiver.receive("evt-1", tenMinutesAgo, signature, BODY)).isEqualTo(TOO_OLD);
        // Sửa thời gian cho mới thì chữ ký không còn khớp.
        assertThat(receiver.receive("evt-1", NOW.getEpochSecond(), signature, BODY)).isEqualTo(BAD_SIGNATURE);
    }

    @Test
    void changingTheEventIdToBypassDeduplicationFails() {
        String signature = WebhookReceiver.sign(SECRET, "evt-1", NOW.getEpochSecond(), BODY);
        assertThat(receiver.receive("evt-2", NOW.getEpochSecond(), signature, BODY)).isEqualTo(BAD_SIGNATURE);
    }
}
