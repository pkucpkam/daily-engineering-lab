package lab.architecture.tx;

import org.springframework.transaction.annotation.Transactional;

/** Cạm bẫy 1 và 2: self-invocation, checked exception. */
public class OrderService {
    private final OrderRepository repo;

    public OrderService(OrderRepository repo) {
        this.repo = repo;
    }

    /** Không có @Transactional; gọi nội bộ một method có @Transactional. */
    public void placeOrderViaThis(String id) {
        this.saveThenFail(id);                         // ❌ self-invocation: không đi qua proxy → không transaction
    }

    @Transactional
    public void saveThenFail(String id) {
        repo.insertOrder(id, "NEW");
        throw new IllegalStateException("lỗi sau khi insert");
    }

    @Transactional
    public void saveThenDeclined(String id) throws PaymentDeclinedException {
        repo.insertOrder(id, "NEW");
        throw new PaymentDeclinedException("thẻ bị từ chối");   // ❌ checked → mặc định COMMIT
    }

    @Transactional(rollbackFor = Exception.class)
    public void saveThenDeclinedRollback(String id) throws PaymentDeclinedException {
        repo.insertOrder(id, "NEW");
        throw new PaymentDeclinedException("thẻ bị từ chối");   // ✅ rollbackFor → rollback
    }
}
