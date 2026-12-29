package lab.arch.integration;

import static lab.arch.integration.PartnerClient.Outcome.DONE;
import static lab.arch.integration.PartnerClient.Outcome.NOT_FOUND;
import static lab.arch.integration.PartnerClient.Outcome.UNKNOWN;
import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PartnerClientTest {
    private final Map<String, String> transfers = new ConcurrentHashMap<>();
    private final AtomicInteger moneyMoved = new AtomicInteger();
    private final CountDownLatch releaseSlowAnswer = new CountDownLatch(1);
    private final ExecutorService workers = Executors.newCachedThreadPool();
    private volatile boolean answerSlowly;
    private HttpServer partner;
    private PartnerClient client;

    @BeforeEach
    void startPartner() throws IOException {
        partner = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        partner.setExecutor(workers);
        partner.createContext("/transfers/", this::handle);
        partner.start();
        URI address = URI.create("http://127.0.0.1:" + partner.getAddress().getPort());
        client = new PartnerClient(address, Duration.ofMillis(500));
    }

    @AfterEach
    void stop() {
        releaseSlowAnswer.countDown();
        partner.stop(0);
        workers.shutdownNow();
    }

    /** Đối tác chuyển tiền xong rồi mới chậm: bên gọi thấy timeout dù tiền đã đi. */
    @Test
    void timeoutDoesNotMeanFailure() throws Exception {
        answerSlowly = true;
        assertThat(client.transfer("T-1", 500_000)).isEqualTo(UNKNOWN);
        assertThat(moneyMoved).hasValue(1);

        assertThat(client.status("T-1")).isEqualTo(DONE);
    }

    @Test
    void retryingWithTheSameIdMovesMoneyOnce() throws Exception {
        answerSlowly = true;
        client.transfer("T-1", 500_000);
        answerSlowly = false;
        assertThat(client.transfer("T-1", 500_000)).isEqualTo(DONE);
        assertThat(moneyMoved).hasValue(1);
    }

    @Test
    void retryingWithANewIdMovesMoneyTwice() throws Exception {
        answerSlowly = true;
        client.transfer("T-1", 500_000);
        answerSlowly = false;
        client.transfer("T-2", 500_000);
        assertThat(moneyMoved).hasValue(2);
    }

    @Test
    void unknownTransferIsNotFound() throws Exception {
        assertThat(client.status("T-404")).isEqualTo(NOT_FOUND);
    }

    private void handle(HttpExchange exchange) throws IOException {
        String id = exchange.getRequestURI().getPath().substring("/transfers/".length());
        if (exchange.getRequestMethod().equals("GET")) {
            exchange.sendResponseHeaders(transfers.containsKey(id) ? 200 : 404, -1);
            exchange.close();
            return;
        }
        String amount = new String(exchange.getRequestBody().readAllBytes());
        if (transfers.putIfAbsent(id, amount) == null) {
            moneyMoved.incrementAndGet();
        }
        if (answerSlowly) {
            try {
                releaseSlowAnswer.await();
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
        }
        exchange.sendResponseHeaders(200, -1);
        exchange.close();
    }
}
