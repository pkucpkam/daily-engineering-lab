package lab.security.spring;

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

@Service
public class OrderService {
    private final Map<Long, Order> orders = new ConcurrentHashMap<>();
    private final OrderPolicy policy;

    OrderService(OrderPolicy policy) {
        this.policy = policy;
        reset();
    }

    void reset() {
        orders.put(1L, new Order(1, "an", "HN", 2_000_000, "NEW"));
        orders.put(2L, new Order(2, "binh", "HN", 80_000_000, "NEW"));
        orders.put(3L, new Order(3, "binh", "HCM", 1_000_000, "NEW"));
    }

    /** SAI có chủ đích: đã đăng nhập, đúng scope là đọc được đơn của bất kỳ ai (BOLA/IDOR). */
    Order findInsecure(long id) { return load(id); }

    /** Trả "không tìm thấy" thay vì 403 để không tiết lộ đơn nào tồn tại. */
    Order find(long id, Authentication user) {
        Order order = load(id);
        if (!policy.canRead(user, order)) throw new NoSuchElementException("order " + id);
        return order;
    }

    @PreAuthorize("hasRole('MANAGER')") // chặn thô: vai trò
    public Order approve(long id, Authentication user) {
        Order order = load(id);
        if (!policy.canApprove(user, order)) throw new AccessDeniedException("order " + id); // chặn mịn: bản ghi
        Order approved = order.withStatus("APPROVED");
        orders.put(id, approved);
        return approved;
    }

    @PreAuthorize("hasRole('ADMIN')")
    public int purge() {
        int count = orders.size();
        orders.clear();
        return count;
    }

    /** SAI có chủ đích: gọi qua this nên không đi qua proxy, @PreAuthorize của purge() bị bỏ qua. */
    public int nightlyCleanup() { return purge(); }

    private Order load(long id) {
        Order order = orders.get(id);
        if (order == null) throw new NoSuchElementException("order " + id);
        return order;
    }
}
