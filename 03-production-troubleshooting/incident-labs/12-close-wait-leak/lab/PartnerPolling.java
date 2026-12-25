import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Job hỏi trạng thái đơn từ đối tác mỗi 20 ms. Chạy: java PartnerPolling.java  rồi xem: netstat -ano | findstr 18080 */
public class PartnerPolling {
    static final int PORT = 18080;

    /** Đối tác giả: trả lời rồi chủ động đóng kết nối (Connection: close). Cứ 5 lần thì trả 1 lần 503. */
    static void startPartner() throws IOException {
        ServerSocket server = new ServerSocket(PORT, 200, InetAddress.getLoopbackAddress());
        Thread.ofPlatform().daemon().start(() -> {
            for (int i = 1; ; i++) {
                try (Socket socket = server.accept()) {
                    BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                    for (String line = in.readLine(); line != null && !line.isEmpty(); line = in.readLine()) { }
                    String status = i % 5 == 0 ? "503 Service Unavailable" : "200 OK";
                    socket.getOutputStream().write(("HTTP/1.1 " + status + "\r\nConnection: close\r\nContent-Length: 4\r\n\r\nDONE").getBytes(StandardCharsets.US_ASCII));
                } catch (IOException e) { /* client ngắt giữa chừng */ }
            }
        });
    }

    static final class PartnerClient {
        private final Set<Socket> openConnections = Collections.newSetFromMap(new IdentityHashMap<>());

        String orderStatus(String orderId) throws IOException {
            Socket socket = new Socket(InetAddress.getLoopbackAddress(), PORT);
            openConnections.add(socket);
            socket.getOutputStream().write(("GET /orders/" + orderId + " HTTP/1.1\r\nHost: partner\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            String statusLine = in.readLine();
            if (!statusLine.contains("200")) {
                throw new IOException("Partner trả về: " + statusLine);
            }
            while (!in.readLine().isEmpty()) { }
            String body = in.readLine();
            socket.close();
            openConnections.remove(socket);
            return body;
        }

        int openConnectionCount() { return openConnections.size(); }
    }

    public static void main(String[] args) throws Exception {
        startPartner();
        PartnerClient client = new PartnerClient();
        System.out.println("pid=" + ProcessHandle.current().pid());
        int failures = 0;
        for (int i = 1; i <= 2500; i++) {
            try { client.orderStatus("A" + i); } catch (IOException e) { failures++; }
            if (i % 250 == 0) System.out.printf("polls=%4d failures=%3d heapUsed=%dMB%n", i, failures,
                    (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20);
            Thread.sleep(3);
        }
        System.out.println("tracked open=" + client.openConnectionCount());
        Thread.sleep(args.length > 0 ? Long.parseLong(args[0]) : 60_000);
    }
}
