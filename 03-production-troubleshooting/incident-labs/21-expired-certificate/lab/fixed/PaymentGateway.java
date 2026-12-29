import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.KeyStore;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509ExtendedKeyManager;

/** Bản đã sửa: chứng chỉ mới có hiệu lực mà không cần khởi động lại. */
public class PaymentGateway {
    private static final char[] PASSWORD = "changeit".toCharArray();
    private static final Path WORK = Path.of("work");
    private static final Path SERVER_STORE = WORK.resolve("server.p12");

    public static void main(String[] args) throws Exception {
        createAuthority();
        Instant firstExpiry = issueCertificate("20S");
        ReloadingKeyManager keyManager = new ReloadingKeyManager();
        HttpsServer server = startServer(keyManager);
        URI address = URI.create("https://localhost:" + server.getAddress().getPort() + "/pay");

        report("T0 vừa khởi động", address);
        issueCertificate("90d");
        System.out.println("   >> job gia hạn: đã ghi chứng chỉ mới vào " + SERVER_STORE);
        // Hệ thật: gọi từ hook của công cụ gia hạn, hoặc kiểm tra file mỗi phút.
        keyManager.reload();
        report("T1 sau khi gia hạn", address);

        while (Instant.now().isBefore(firstExpiry.plusSeconds(1))) {
            Thread.sleep(200);
        }
        report("T2 chứng chỉ đầu tiên đã hết hạn", address);
        server.stop(0);
    }

    private static HttpsServer startServer(KeyManager keyManager) throws Exception {
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(new KeyManager[] {keyManager}, null, null);
        HttpsServer server = HttpsServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setHttpsConfigurator(new HttpsConfigurator(context));
        server.createContext("/pay", exchange -> {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        return server;
    }

    /**
     * SSLContext bị server giữ luôn từ lúc cấu hình, nên thay nó là vô ích. Key manager thì được hỏi
     * ở mỗi lần bắt tay, vì vậy chỗ thay chứng chỉ phải nằm ở đây.
     */
    private static final class ReloadingKeyManager extends X509ExtendedKeyManager {
        private volatile X509ExtendedKeyManager current;

        ReloadingKeyManager() throws Exception {
            current = loadKeyManager();
        }

        /** Nạp lỗi thì giữ bản đang chạy: chứng chỉ cũ còn hạn vẫn tốt hơn không có gì. */
        void reload() {
            try {
                current = loadKeyManager();
                System.out.println("   >> server: đã nạp lại chứng chỉ");
            } catch (Exception failure) {
                System.out.println("   >> server: NẠP LẠI THẤT BẠI, giữ bản cũ: " + failure);
            }
        }

        @Override
        public String chooseEngineServerAlias(String keyType, Principal[] issuers, SSLEngine engine) {
            return current.chooseEngineServerAlias(keyType, issuers, engine);
        }

        @Override
        public String chooseServerAlias(String keyType, Principal[] issuers, Socket socket) {
            return current.chooseServerAlias(keyType, issuers, socket);
        }

        @Override
        public String[] getServerAliases(String keyType, Principal[] issuers) {
            return current.getServerAliases(keyType, issuers);
        }

        @Override
        public X509Certificate[] getCertificateChain(String alias) {
            return current.getCertificateChain(alias);
        }

        @Override
        public PrivateKey getPrivateKey(String alias) {
            return current.getPrivateKey(alias);
        }

        @Override
        public String[] getClientAliases(String keyType, Principal[] issuers) {
            return current.getClientAliases(keyType, issuers);
        }

        @Override
        public String chooseClientAlias(String[] keyTypes, Principal[] issuers, Socket socket) {
            return current.chooseClientAlias(keyTypes, issuers, socket);
        }

        private static X509ExtendedKeyManager loadKeyManager() throws Exception {
            KeyManagerFactory factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            factory.init(KeyStore.getInstance(SERVER_STORE.toFile(), PASSWORD), PASSWORD);
            return (X509ExtendedKeyManager) factory.getKeyManagers()[0];
        }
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
