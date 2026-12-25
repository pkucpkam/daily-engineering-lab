import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.Locale;

/** Mô phỏng kubelet + một app khởi động chậm. 1 giây trong lab = 20 ms thật. */
public class ProbeLab {
    record Probe(int initialDelay, int period, int timeout, int failureThreshold) {}

    static final int CATALOG_ROWS = 3_000_000;
    static final int ROWS_PER_SECOND = 50_000;
    static final Probe STARTUP = new Probe(0, 5, 1, 36);
    static final Probe LIVENESS = new Probe(0, 20, 5, 4);
    static final int MAX_RESTARTS = 4;
    static final int SCALE_MS = 20;

    static final int PORT = freePort();
    static long startedAt;
    static final HttpClient HTTP = HttpClient.newHttpClient();

    static final class App {
        private volatile boolean stopped;
        private volatile HttpServer server;

        void start() {
            log("app", "Starting CatalogApplication using Java 21");
            Thread.ofPlatform().daemon().start(() -> {
                for (int rows = 0; rows < CATALOG_ROWS && !stopped; rows += ROWS_PER_SECOND) {
                    if (rows > 0 && rows % 500_000 == 0) log("app", "CatalogCache loaded " + rows + " rows");
                    pause(1);
                }
                if (stopped) return;
                try {
                    server = HttpServer.create(new InetSocketAddress("localhost", PORT), 0);
                    server.createContext("/healthz", exchange -> {
                        exchange.sendResponseHeaders(200, -1);
                        exchange.close();
                    });
                    server.start();
                    log("app", "Tomcat started on port 8080, ready to serve");
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
        }

        void stop() {
            stopped = true;
            if (server != null) server.stop(0);
        }
    }

    static boolean healthy(Probe probe) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + PORT + "/healthz"))
                    .timeout(Duration.ofMillis(Math.max(200, (long) probe.timeout() * SCALE_MS))).build();
            return HTTP.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }

    /** true: probe đạt ít nhất một lần (startup) hoặc hết thời gian quan sát mà vẫn sống (liveness). */
    static boolean watch(String name, Probe probe, boolean stopOnSuccess) {
        pause(probe.initialDelay());
        int failures = 0;
        for (int i = 0; i < 40; i++) {
            if (healthy(probe)) {
                failures = 0;
                if (stopOnSuccess) return true;
            } else {
                failures++;
                log("kubelet", name + " probe failed (" + failures + "/" + probe.failureThreshold() + "): connect: connection refused");
                if (failures >= probe.failureThreshold()) return false;
            }
            pause(probe.period());
        }
        return true;
    }

    public static void main(String[] args) {
        HTTP.toString();                                     // nạp HttpClient trước khi bấm giờ
        startedAt = System.nanoTime();
        int backoff = 10;
        for (int restarts = 0; restarts <= MAX_RESTARTS; restarts++) {
            log("kubelet", "Started container app (restartCount=" + restarts + ")");
            App app = new App();
            app.start();
            boolean alive = (STARTUP == null || watch("Startup", STARTUP, true)) && watch("Liveness", LIVENESS, false);
            if (alive) {
                log("kubelet", "container healthy, restartCount=" + restarts);
                app.stop();
                return;
            }
            app.stop();
            log("kubelet", "Container app failed liveness probe, will be restarted (exitCode=143)");
            log("kubelet", "Back-off restarting failed container, waiting " + backoff + "s");
            pause(backoff);
            backoff = Math.min(300, backoff * 2);
        }
        log("lab", "gave up after " + MAX_RESTARTS + " restarts: app never became ready");
    }

    static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static void log(String source, String message) {
        System.out.printf(Locale.ROOT, "t=%4ds [%s] %s%n", (System.nanoTime() - startedAt) / 1_000_000 / SCALE_MS, source, message);
    }

    static void pause(int seconds) {
        try {
            Thread.sleep((long) seconds * SCALE_MS);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
