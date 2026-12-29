package lab.arch.integration;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Cửa vào: xác minh, bỏ bản trùng, cất lại. Xử lý nghiệp vụ là việc của bước sau. */
public final class WebhookReceiver {
    public enum Result { ACCEPTED, DUPLICATE, BAD_SIGNATURE, TOO_OLD }

    private static final Duration TOLERANCE = Duration.ofMinutes(5);
    private final byte[] secret;
    private final Clock clock;
    // Trong hệ thật đây là bảng webhook_inbox có UNIQUE (partner, event_id).
    private final Set<String> inbox = ConcurrentHashMap.newKeySet();
    private final AtomicInteger processed = new AtomicInteger();

    public WebhookReceiver(byte[] secret, Clock clock) {
        this.secret = secret.clone();
        this.clock = clock;
    }

    public Result receive(String eventId, long timestamp, String signature, byte[] rawBody) {
        // Kiểm chữ ký trước: thời gian và mã sự kiện chỉ đáng tin khi chữ ký bao trùm cả hai.
        byte[] expected = sign(secret, eventId, timestamp, rawBody).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.UTF_8))) {
            return Result.BAD_SIGNATURE;
        }
        if (Duration.between(Instant.ofEpochSecond(timestamp), clock.instant()).abs().compareTo(TOLERANCE) > 0) {
            return Result.TOO_OLD;
        }
        if (!inbox.add(eventId)) {
            return Result.DUPLICATE;
        }
        processed.incrementAndGet();
        return Result.ACCEPTED;
    }

    public int processedCount() {
        return processed.get();
    }

    public static String sign(byte[] secret, String eventId, long timestamp, byte[] rawBody) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            mac.update((eventId + "." + timestamp + ".").getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(mac.doFinal(rawBody));
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
