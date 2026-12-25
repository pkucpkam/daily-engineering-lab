import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Mô phỏng một consumer group của Kafka trong một JVM. Không cần broker.
 * Thời gian rút ngắn 100 lần: 3 giây ở đây tương ứng 5 phút trên production.
 */
public class ScoringConsumer {
    static final int PARTITIONS = 4;
    static final int MAX_POLL_RECORDS = 10;               // 10 × 70 ms = 0,7 s, còn biên 4 lần so với 3 s
    static final Duration MAX_POLL_INTERVAL = Duration.ofMillis(3000);
    static final int ORDERS_PER_SECOND = 20;
    static final Duration RUN_TIME = Duration.ofSeconds(20);
    static final long STARTED_AT = System.nanoTime();

    public static void main(String[] args) throws Exception {
        int backlogPerPartition = args.length > 0 ? Integer.parseInt(args[0]) : 100;
        int fraudApiMillis = args.length > 1 ? Integer.parseInt(args[1]) : 70;
        MiniKafka kafka = new MiniKafka(backlogPerPartition);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            executor.submit(() -> kafka.produceUntilDone());
            executor.submit(() -> kafka.expireSlowMembers());
            executor.submit(() -> new Worker("consumer-1", kafka, fraudApiMillis).run());
            executor.submit(() -> new Worker("consumer-2", kafka, fraudApiMillis).run());
            for (int second = 2; second <= RUN_TIME.toSeconds(); second += 2) {
                Thread.sleep(2000);
                log("metrics", "lag=%d rebalances=%d scored=%d distinct=%d", kafka.lag(), kafka.generation(),
                        Worker.SCORED.get(), Worker.DISTINCT.size());
            }
            executor.shutdownNow();
        }
    }

    record Order(int partition, long offset) {}
    record Batch(int generation, List<Order> orders) {}
    static final class CommitFailedException extends RuntimeException {
        CommitFailedException(String message) { super(message); }
    }

    static final class Worker {
        static final AtomicInteger SCORED = new AtomicInteger();
        static final Set<Order> DISTINCT = ConcurrentHashMap.newKeySet();
        private final String name;
        private final MiniKafka kafka;
        private final int fraudApiMillis;

        Worker(String name, MiniKafka kafka, int fraudApiMillis) {
            this.name = name;
            this.kafka = kafka;
            this.fraudApiMillis = fraudApiMillis;
        }

        Void run() throws InterruptedException {
            while (true) {
                Batch batch = kafka.poll(name, MAX_POLL_RECORDS);
                if (batch.orders().isEmpty()) {
                    Thread.sleep(50);
                    continue;
                }
                long start = System.nanoTime();
                scoreInParallel(batch.orders());
                long millis = (System.nanoTime() - start) / 1_000_000;
                try {
                    kafka.commit(name, batch);
                    log(name, "processed %d records in %d ms, committed", batch.orders().size(), millis);
                } catch (CommitFailedException e) {
                    log(name, "processed %d records in %d ms, CommitFailedException: %s", batch.orders().size(), millis, e.getMessage());
                }
            }
        }

        /** Các đơn độc lập với nhau nên gọi song song; vẫn commit sau khi CẢ lô xong. */
        private void scoreInParallel(List<Order> orders) throws InterruptedException {
            try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                List<Callable<Void>> calls = orders.stream().<Callable<Void>>map(order -> () -> { score(order); return null; }).toList();
                for (Future<Void> call : executor.invokeAll(calls)) {
                    if (call.state() == Future.State.FAILED) throw new IllegalStateException(call.exceptionNow());
                }
            }
        }

        private void score(Order order) throws InterruptedException {
            Thread.sleep(fraudApiMillis);          // gọi API chấm điểm gian lận
            SCORED.incrementAndGet();
            DISTINCT.add(order);
        }
    }

    /** Phần hành vi của broker/coordinator cần cho bài này. */
    static final class MiniKafka {
        private final long[] endOffsets = new long[PARTITIONS];
        private final long[] committed = new long[PARTITIONS];
        private final Map<Integer, Long> positions = new HashMap<>();
        private final TreeMap<String, Long> members = new TreeMap<>();     // thành viên → lần poll gần nhất
        private int generation;

        MiniKafka(int backlogPerPartition) { Arrays.fill(endOffsets, backlogPerPartition); }

        Void produceUntilDone() throws InterruptedException {
            for (int i = 0; ; i++) {
                Thread.sleep(1000 / ORDERS_PER_SECOND);
                synchronized (this) { endOffsets[i % PARTITIONS]++; }
            }
        }

        Void expireSlowMembers() throws InterruptedException {
            while (true) {
                Thread.sleep(50);
                synchronized (this) {
                    List<String> slow = members.entrySet().stream()
                            .filter(e -> System.nanoTime() - e.getValue() > MAX_POLL_INTERVAL.toNanos()).map(Map.Entry::getKey).toList();
                    for (String member : slow) {
                        members.remove(member);
                        rebalance(member + " left the group: poll timeout has expired");
                    }
                }
            }
        }

        synchronized Batch poll(String member, int maxRecords) {
            if (members.put(member, System.nanoTime()) == null) rebalance(member + " joined");
            List<String> names = List.copyOf(members.keySet());
            List<Order> orders = new ArrayList<>();
            for (int p = 0; p < PARTITIONS; p++) {
                if (!names.get(p % names.size()).equals(member)) continue;
                long position = positions.getOrDefault(p, committed[p]);
                while (position < endOffsets[p] && orders.size() < maxRecords) orders.add(new Order(p, position++));
                positions.put(p, position);
            }
            return new Batch(generation, orders);
        }

        synchronized void commit(String member, Batch batch) {
            if (!members.containsKey(member) || batch.generation() != generation)
                throw new CommitFailedException("the group has already rebalanced and assigned the partitions to another member");
            for (Order order : batch.orders()) committed[order.partition()] = Math.max(committed[order.partition()], order.offset() + 1);
        }

        private void rebalance(String reason) {
            generation++;
            positions.clear();                     // chủ mới đọc lại từ offset đã commit
            log("coordinator", "rebalance #%d (%s), members=%s", generation, reason, members.keySet());
        }

        synchronized int generation() { return generation; }
        synchronized long lag() {
            long lag = 0;
            for (int p = 0; p < PARTITIONS; p++) lag += endOffsets[p] - committed[p];
            return lag;
        }
    }

    static void log(String source, String format, Object... args) {
        System.out.printf("%6.2fs %-12s %s%n", (System.nanoTime() - STARTED_AT) / 1e9, source, String.format(format, args));
    }
}
