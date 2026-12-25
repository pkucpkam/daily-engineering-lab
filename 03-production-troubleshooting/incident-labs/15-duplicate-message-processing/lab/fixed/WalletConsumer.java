import java.util.*;

/**
 * Trừ tiền ví theo sự kiện OrderPlaced. Broker, cổng thanh toán và sổ cái được mô phỏng trong bộ nhớ;
 * chúng "sống sót" khi consumer chết, giống các hệ thống bên ngoài thật.
 */
public class WalletConsumer {
    record OrderPlaced(String eventId, String orderId, String customer, long amount) {}
    record Charge(String chargeId, String idempotencyKey, String orderId, String customer, long amount) {}
    static final class ProcessKilled extends RuntimeException {}

    static final int COMMIT_EVERY = 5;

    public static void main(String[] args) {
        Topic topic = new Topic();
        for (int i = 1; i <= 20; i++) topic.append(new OrderPlaced("evt-" + i, "order-" + (100 + i), "cust-" + (1 + i % 7), 50_000L * (1 + i % 4)));
        topic.append(new OrderPlaced("evt-12", "order-112", "cust-6", 50_000));      // producer gửi lại sau timeout
        Gateway gateway = new Gateway();

        run("pod-a", topic, gateway, 13);          // deploy: pod-a bị thay khi đang làm việc
        run("pod-b", topic, gateway, -1);

        System.out.println("--- charges ---");
        gateway.charges.values().forEach(c -> System.out.printf("%s %-9s %-7s %,8d key=%s%n", c.chargeId(), c.orderId(), c.customer(), c.amount(), c.idempotencyKey()));
        long orders = topic.records.stream().map(OrderPlaced::orderId).distinct().count();
        System.out.printf("--- summary --- orders=%d charges=%d%n", orders, gateway.charges.size());
    }

    static void run(String pod, Topic topic, Gateway gateway, int killedAtOffset) {
        System.out.printf("[%s] started, committed offset=%d%n", pod, topic.committed);
        try {
            int sinceCommit = 0;
            for (int offset = topic.committed; offset < topic.records.size(); offset++) {
                OrderPlaced event = topic.records.get(offset);
                handle(pod, offset, event, gateway);
                if (offset == killedAtOffset) throw new ProcessKilled();
                if (++sinceCommit == COMMIT_EVERY) {
                    topic.committed = offset + 1;
                    sinceCommit = 0;
                    System.out.printf("[%s] committed offset=%d%n", pod, topic.committed);
                }
            }
            topic.committed = topic.records.size();
            System.out.printf("[%s] committed offset=%d, idle%n", pod, topic.committed);
        } catch (ProcessKilled killed) {
            // kill -9: không có gì được dọn dẹp, không có dòng log nào
        }
    }

    static void handle(String pod, int offset, OrderPlaced event, Gateway gateway) {
        String idempotencyKey = "charge-" + event.orderId();      // cùng một ý định → cùng một khóa, dù xử lý lại bao nhiêu lần
        Charge charge = gateway.charge(idempotencyKey, event);
        System.out.printf("[%s] offset=%d event=%s order=%s charged %,d -> %s%n", pod, offset, event.eventId(), event.orderId(), event.amount(), charge.chargeId());
    }

    static final class Topic {
        final List<OrderPlaced> records = new ArrayList<>();
        int committed;
        void append(OrderPlaced event) { records.add(event); }
    }

    /** Cổng thanh toán: cùng Idempotency-Key thì trả lại kết quả cũ. */
    static final class Gateway {
        final Map<String, Charge> charges = new LinkedHashMap<>();
        Charge charge(String idempotencyKey, OrderPlaced event) {
            return charges.computeIfAbsent(idempotencyKey, key ->
                    new Charge("ch_%03d".formatted(charges.size() + 1), key, event.orderId(), event.customer(), event.amount()));
        }
    }
}
