import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.LongAdder;

/** DNS server giả + resolver theo đúng luật search/ndots của resolv.conf. Mỗi gói mang một tên dạng chữ. */
public class DnsLab {
    static final List<String> SEARCH = List.of("shop.svc.cluster.local", "svc.cluster.local", "cluster.local", "ap-southeast-1.compute.internal");
    static final int NDOTS = 5;
    static final String TARGET = "api.partner-pay.com";
    static final int REQUESTS = 2_000;
    static final double PACKET_LOSS = 0.002;
    static final int RESOLVER_TIMEOUT_MS = 5_000;

    static final Map<String, LongAdder> QUERIES = new ConcurrentHashMap<>();
    static final LongAdder TIMEOUTS = new LongAdder();

    static void startDnsServer(DatagramSocket socket) {
        Random random = new Random(17);
        ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
        Thread.ofPlatform().daemon().start(() -> {
            byte[] buffer = new byte[512];
            while (true) {
                try {
                    DatagramPacket in = new DatagramPacket(buffer, buffer.length);
                    socket.receive(in);
                    String question = new String(in.getData(), 0, in.getLength(), StandardCharsets.UTF_8);   // "A api.partner-pay.com."
                    QUERIES.computeIfAbsent(question, k -> new LongAdder()).increment();
                    if (random.nextDouble() < PACKET_LOSS) continue;                                           // gói rơi (tranh chấp conntrack)
                    SocketAddress client = in.getSocketAddress();
                    workers.submit(() -> {
                        Thread.sleep(1);
                        byte[] answer = (question.endsWith(" " + TARGET + ".") ? "NOERROR" : "NXDOMAIN").getBytes(StandardCharsets.UTF_8);
                        socket.send(new DatagramPacket(answer, answer.length, client));
                        return null;
                    });
                } catch (Exception e) {
                    return;
                }
            }
        });
    }

    static boolean query(String question, int port) throws Exception {
        try (DatagramSocket socket = new DatagramSocket()) {
            byte[] payload = question.getBytes(StandardCharsets.UTF_8);
            byte[] buffer = new byte[64];
            for (int attempt = 0; attempt < 3; attempt++) {
                socket.setSoTimeout(RESOLVER_TIMEOUT_MS);
                socket.send(new DatagramPacket(payload, payload.length, InetAddress.getLoopbackAddress(), port));
                try {
                    DatagramPacket reply = new DatagramPacket(buffer, buffer.length);
                    socket.receive(reply);
                    return new String(reply.getData(), 0, reply.getLength(), StandardCharsets.UTF_8).equals("NOERROR");
                } catch (SocketTimeoutException lost) {
                    TIMEOUTS.increment();
                }
            }
            throw new UnknownHostException(question);
        }
    }

    static List<String> candidates(String name) {
        if (name.endsWith(".")) return List.of(name);
        List<String> withSuffix = SEARCH.stream().map(suffix -> name + "." + suffix + ".").toList();
        List<String> result = new ArrayList<>(withSuffix);
        boolean absoluteFirst = name.chars().filter(c -> c == '.').count() >= NDOTS;
        result.add(absoluteFirst ? 0 : result.size(), name + ".");
        return result;
    }

    static void resolve(String name, int port) throws Exception {
        for (String candidate : candidates(name)) {
            boolean ipv4 = query("A " + candidate, port);
            query("AAAA " + candidate, port);
            if (ipv4) return;
        }
        throw new UnknownHostException(name);
    }

    public static void main(String[] args) throws Exception {
        try (DatagramSocket server = new DatagramSocket(0, InetAddress.getLoopbackAddress());
             ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            startDnsServer(server);
            Semaphore concurrency = new Semaphore(50);
            List<Future<Long>> futures = new ArrayList<>();
            for (int i = 0; i < REQUESTS; i++) {
                futures.add(pool.submit(() -> {
                    concurrency.acquire();
                    try {
                        long start = System.nanoTime();
                        resolve(TARGET, server.getLocalPort());
                        return (System.nanoTime() - start) / 1_000_000;
                    } finally {
                        concurrency.release();
                    }
                }));
            }
            List<Long> latencies = new ArrayList<>();
            for (Future<Long> future : futures) latencies.add(future.get());
            Collections.sort(latencies);
            long total = QUERIES.values().stream().mapToLong(LongAdder::sum).sum();
            System.out.printf(Locale.ROOT, "lookups=%d dns_queries=%d queries_per_lookup=%.1f resolver_timeouts=%d%n",
                    REQUESTS, total, (double) total / REQUESTS, TIMEOUTS.sum());
            System.out.printf(Locale.ROOT, "lookup latency ms: p50=%d p90=%d p99=%d max=%d  over_5s=%d%n", latencies.get(REQUESTS / 2),
                    latencies.get(REQUESTS * 90 / 100), latencies.get(REQUESTS * 99 / 100), latencies.get(REQUESTS - 1),
                    latencies.stream().filter(ms -> ms >= 5_000).count());
            System.out.println("--- top queries");
            QUERIES.entrySet().stream().sorted(Comparator.comparing(Map.Entry::getKey))
                    .forEach(e -> System.out.printf("%6d  %s%n", e.getValue().sum(), e.getKey()));
        }
    }
}
