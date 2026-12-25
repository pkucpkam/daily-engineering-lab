# DIST-12 · Lab — Saga có tiêm lỗi

> **Mục tiêu:** cài orchestrator, để tin nhắn bị trùng, mất, trễ, và kiểm tra bất biến.
> **Thời lượng:** 2–3 giờ · **Cấp:** L3 · Chỉ cần JDK 21.
> ✅ **Khung mô phỏng (dòng 1 của bảng) đã chạy** (Windows 11, i5-11400H, JDK 21, 2026-12-25); các biến thể 2–5 và phần mở rộng chưa. Số tham khảo nằm cuối file.

## 1. Khung mô phỏng
Một tiến trình, thời gian ảo. "Mạng" giao tin ngẫu nhiên: trùng, trễ (nên đảo thứ tự), mất.
```java
import java.util.*;

public class SagaLab {
    record Message(long at, String to, String type, int saga) {}

    static final Random random = new Random(11);
    static final PriorityQueue<Message> network = new PriorityQueue<>(Comparator.comparingLong(Message::at));
    static long now;

    static void send(String to, String type, int saga) {
        if (random.nextInt(100) < 5) return;                                     // 5% mất
        network.add(new Message(now + 10 + random.nextInt(500), to, type, saga));
        if (random.nextInt(100) < 5) network.add(new Message(now + 10 + random.nextInt(500), to, type, saga));  // 5% trùng
    }

    // --- Inventory ---
    static int available = 500, reserved = 0;
    static final Map<Integer, String> reservations = new HashMap<>();

    static void inventory(Message m) {
        switch (m.type()) {
            case "RESERVE" -> {
                if (!reservations.containsKey(m.saga()) && available > 0) {
                    available--; reserved++; reservations.put(m.saga(), "RESERVED");
                }
                send("saga", "RESERVED".equals(reservations.get(m.saga())) ? "STOCK_OK" : "STOCK_FAILED", m.saga());
            }
            case "RELEASE" -> {
                if ("RESERVED".equals(reservations.get(m.saga()))) { available++; reserved--; }
                reservations.put(m.saga(), "CANCELLED");                         // bia mộ kể cả khi chưa từng giữ
                send("saga", "RELEASED", m.saga());
            }
        }
    }

    // --- Payment ---
    static final Map<Integer, Boolean> charges = new HashMap<>();

    static void payment(Message m) {
        boolean success = charges.computeIfAbsent(m.saga(), id -> random.nextInt(100) < 80);   // 20% thẻ bị từ chối
        send("saga", success ? "PAY_OK" : "PAY_FAILED", m.saga());
    }

    // --- Orchestrator ---
    enum State { RESERVING, CHARGING, RELEASING, COMPLETED, CANCELLED, REJECTED }
    static final Map<Integer, State> sagas = new HashMap<>();

    static void enter(int saga, State state) {
        sagas.put(saga, state);
        switch (state) {
            case RESERVING -> send("inventory", "RESERVE", saga);
            case CHARGING -> send("payment", "CHARGE", saga);
            case RELEASING -> send("inventory", "RELEASE", saga);
            default -> { return; }
        }
        network.add(new Message(now + 2_000, "saga", "TIMEOUT_" + state, saga)); // đồng hồ báo của chính saga, không mất
    }

    static void saga(Message m) {
        State state = sagas.get(m.saga());
        if (m.type().equals("TIMEOUT_" + state)) { enter(m.saga(), state); return; }   // gửi lại, không đoán kết quả
        switch (state) {
            case RESERVING -> {
                if (m.type().equals("STOCK_OK")) enter(m.saga(), State.CHARGING);
                if (m.type().equals("STOCK_FAILED")) enter(m.saga(), State.REJECTED);
            }
            case CHARGING -> {
                if (m.type().equals("PAY_OK")) enter(m.saga(), State.COMPLETED);
                if (m.type().equals("PAY_FAILED")) enter(m.saga(), State.RELEASING);
            }
            case RELEASING -> { if (m.type().equals("RELEASED")) enter(m.saga(), State.CANCELLED); }
            default -> { }                                                       // đã kết thúc: bỏ qua tin muộn
        }
    }

    public static void main(String[] args) {
        for (int i = 0; i < 600; i++) enter(i, State.RESERVING);
        while (!network.isEmpty()) {
            Message m = network.poll();
            now = m.at();
            switch (m.to()) {
                case "inventory" -> inventory(m);
                case "payment" -> payment(m);
                default -> saga(m);
            }
        }
        Map<State, Integer> totals = new EnumMap<>(State.class);
        sagas.values().forEach(s -> totals.merge(s, 1, Integer::sum));
        int completed = totals.getOrDefault(State.COMPLETED, 0);
        System.out.println(totals + " thời gian ảo=" + now + " ms");
        System.out.println("available=" + available + " reserved=" + reserved + " (reserved phải = COMPLETED = " + completed + ")");
        long paidNotCompleted = charges.entrySet().stream()
                .filter(e -> e.getValue() && sagas.get(e.getKey()) != State.COMPLETED).count();
        System.out.println("trừ tiền mà không hoàn tất: " + paidNotCompleted);
    }
}
```

## 2. Nhiệm vụ
Trước mỗi lần, **dự đoán** bất biến nào vỡ.

| # | Thay đổi | Dự đoán | reserved so với COMPLETED | trừ tiền không hoàn tất |
| :---: | :--- | :--- | :--- | ---: |
| 1 | giữ nguyên | | | |
| 2 | bỏ việc gửi lại khi timeout (`return` luôn) | | | |
| 3 | timeout ở `CHARGING` → sang `RELEASING` | | | |
| 4 | `RELEASE` bỏ dòng ghi bia mộ khi chưa có reservation, và timeout ở `RESERVING` → `RELEASING` | | | |
| 5 | bỏ `containsKey` (giữ kho không lũy đẳng) | | | |

## 3. Mở rộng
- Bước thứ tư (vận đơn) sau pivot, thử tới khi được.
- Orchestrator crash: lưu `sagas` vào PostgreSQL, giết tiến trình, chạy tiếp.
- Khách hủy giữa chừng (E7).

## Khi gặp lỗi
- Không bao giờ kết thúc: một trạng thái không có đường ra khi mất tin. Đó chính là bug saga treo.

## Số tham khảo (dòng 1, giữ nguyên)
<details><summary>Mở sau khi đã dự đoán</summary>

`COMPLETED=412, CANCELLED=117, REJECTED=71`, `available=88 reserved=412`, trừ tiền mà không hoàn tất: 0.
</details>
