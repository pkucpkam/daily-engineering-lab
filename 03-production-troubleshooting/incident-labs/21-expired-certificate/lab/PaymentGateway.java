import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/** Cổng thanh toán HTTPS và một job gia hạn chứng chỉ. Khoảng 90 ngày được nén lại còn 20 giây. */
public class PaymentGateway {
    private static final char[] PASSWORD = "changeit".toCharArray();
    private static final Path WORK = Path.of("work");
    private static final Path SERVER_STORE = WORK.resolve("server.p12");

    public static void main(String[] args) throws Exception {
        createAuthority();
        Instant firstExpiry = issueCertificate("20S");
        HttpsServer server = startServer();
        URI address = URI.create("https://localhost:" + server.getAddress().getPort() + "/pay");

        report("T0 vừa khởi động", address);
        issueCertificate("90d");
        System.out.println("   >> job gia hạn: đã ghi chứng chỉ mới vào " + SERVER_STORE);
        report("T1 sau khi gia hạn", address);

        while (Instant.now().isBefore(firstExpiry.plusSeconds(1))) {
            Thread.sleep(200);
        }
        report("T2 chứng chỉ đầu tiên đã hết hạn", address);
        server.stop(0);
    }

    private static HttpsServer startServer() throws Exception {
        HttpsServer server = HttpsServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setHttpsConfigurator(new HttpsConfigurator(loadContext(SERVER_STORE)));
        server.createContext("/pay", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        return server;
    }

    private static SSLContext loadContext(Path store) throws Exception {
        KeyStore keys = KeyStore.getInstance(store.toFile(), PASSWORD);
        KeyManagerFactory keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagers.init(keys, PASSWORD);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(keyManagers.getKeyManagers(), null, null);
        return context;
    }

    private static void report(String moment, URI address) throws Exception {
        String result;
        // Client mới mỗi lần: kết nối cũ còn mở thì không bắt tay lại, nên không thấy lỗi.
        try (HttpClient client = HttpClient.newBuilder().sslContext(trustingContext()).build()) {
            result = "HTTP " + client.send(HttpRequest.newBuilder(address).build(), BodyHandlers.discarding()).statusCode();
        } catch (IOException failure) {
            Throwable cause = failure;
            while (cause.getCause() != null) {
                cause = cause.getCause();
            }
            result = cause.toString();
        }
        System.out.printf("%-36s client: %s%n%-36s trên đĩa: hết hạn %s%n", moment, result, "", certificateOnDisk().getNotAfter().toInstant());
    }

    private static X509Certificate certificateOnDisk() throws Exception {
        return (X509Certificate) KeyStore.getInstance(SERVER_STORE.toFile(), PASSWORD).getCertificate("server");
    }

    private static SSLContext trustingContext() throws Exception {
        TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(KeyStore.getInstance(WORK.resolve("trust.p12").toFile(), PASSWORD));
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, trust.getTrustManagers(), null);
        return context;
    }

    private static void createAuthority() throws Exception {
        Files.createDirectories(WORK);
        for (String name : List.of("ca.p12", "trust.p12", "server.p12")) {
            Files.deleteIfExists(WORK.resolve(name));
        }
        keytool("-genkeypair", "-alias", "ca", "-keyalg", "EC", "-dname", "CN=Lab CA", "-ext", "bc:c", "-validity", "365", "-keystore", "ca.p12");
        keytool("-exportcert", "-alias", "ca", "-keystore", "ca.p12", "-file", "ca.cer");
        keytool("-importcert", "-noprompt", "-alias", "ca", "-file", "ca.cer", "-keystore", "trust.p12");
    }

    /** Ghi keystore mới bằng cách tạo file tạm rồi đổi tên, như một công cụ gia hạn thật. */
    private static Instant issueCertificate(String remaining) throws Exception {
        Files.deleteIfExists(WORK.resolve("next.p12"));
        keytool("-genkeypair", "-alias", "server", "-keyalg", "EC", "-dname", "CN=localhost", "-keystore", "next.p12");
        keytool("-certreq", "-alias", "server", "-keystore", "next.p12", "-file", "server.csr");
        // Thời hạn 90 ngày, lùi ngày bắt đầu để chỉ còn lại đúng phần muốn thử.
        String start = remaining.equals("90d") ? "-1H" : "-90d+" + remaining;
        keytool("-gencert", "-alias", "ca", "-keystore", "ca.p12", "-infile", "server.csr", "-outfile", "server.cer",
                "-startdate", start, "-validity", "90", "-ext", "san=dns:localhost");
        keytool("-importcert", "-noprompt", "-alias", "ca", "-file", "ca.cer", "-keystore", "next.p12");
        keytool("-importcert", "-noprompt", "-alias", "server", "-file", "server.cer", "-keystore", "next.p12");
        Files.move(WORK.resolve("next.p12"), SERVER_STORE, StandardCopyOption.REPLACE_EXISTING);
        return certificateOnDisk().getNotAfter().toInstant();
    }

    private static void keytool(String... arguments) throws Exception {
        List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "keytool").toString()));
        command.addAll(List.of(arguments));
        command.addAll(List.of("-storepass", new String(PASSWORD), "-storetype", "PKCS12"));
        Process process = new ProcessBuilder(command).directory(WORK.toFile()).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        if (process.waitFor() != 0) {
            throw new IllegalStateException(output);
        }
    }
}
