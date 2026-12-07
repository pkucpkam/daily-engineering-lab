package lab.incident.heapleak;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Event bus singleton mô phỏng kênh thông báo sự kiện đơn hàng trong application server.
 */
public final class OrderEventBus {

    public interface OrderListener {
        void onOrderDispatched(String orderId);
    }

    private final List<OrderListener> listeners = new CopyOnWriteArrayList<>();

    public void subscribe(OrderListener listener) {
        listeners.add(listener);
    }

    public void unsubscribe(OrderListener listener) {
        listeners.remove(listener);
    }

    public void publish(String orderId) {
        for (OrderListener listener : listeners) {
            listener.onOrderDispatched(orderId);
        }
    }

    public int activeListenerCount() {
        return listeners.size();
    }
}

