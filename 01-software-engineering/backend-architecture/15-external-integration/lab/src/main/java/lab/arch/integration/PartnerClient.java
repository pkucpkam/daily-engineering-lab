package lab.arch.integration;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;

/** Gọi đối tác chuyển tiền. Có ba kết quả, không phải hai: không nhận được trả lời là UNKNOWN. */
public final class PartnerClient {
    public enum Outcome { DONE, REJECTED, NOT_FOUND, UNKNOWN }

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private final URI baseUri;
    private final Duration timeout;

    public PartnerClient(URI baseUri, Duration timeout) {
        this.baseUri = baseUri;
        this.timeout = timeout;
    }

    /** Cùng transferId thì gửi lại bao nhiêu lần đối tác cũng chỉ chuyển một lần. */
    public Outcome transfer(String transferId, long amount) throws InterruptedException {
        return send(request("/transfers/" + transferId).PUT(BodyPublishers.ofString(Long.toString(amount))));
    }

    public Outcome status(String transferId) throws InterruptedException {
        return send(request("/transfers/" + transferId).GET());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(baseUri.resolve(path)).timeout(timeout);
    }

    private Outcome send(HttpRequest.Builder request) throws InterruptedException {
        try {
            int status = http.send(request.build(), BodyHandlers.discarding()).statusCode();
            if (status / 100 == 2) {
                return Outcome.DONE;
            }
            if (status == 404) {
                return Outcome.NOT_FOUND;
            }
            // 408 và 429 là "thử lại sau". 5xx không cho biết tiền đã đi hay chưa.
            return status / 100 == 4 && status != 408 && status != 429 ? Outcome.REJECTED : Outcome.UNKNOWN;
        } catch (IOException noAnswer) {
            return Outcome.UNKNOWN;
        }
    }
}
