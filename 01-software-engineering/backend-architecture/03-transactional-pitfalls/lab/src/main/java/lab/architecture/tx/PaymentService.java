package lab.architecture.tx;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Cạm bẫy 5: gọi HTTP bên trong transaction giữ DB connection suốt thời gian chờ mạng. */
public class PaymentService {
    private final OrderRepository repo;
    private final PartnerClient partner;
    private final TransactionTemplate tx;

    public PaymentService(OrderRepository repo, PartnerClient partner, TransactionTemplate tx) {
        this.repo = repo;
        this.partner = partner;
        this.tx = tx;
    }

    @Transactional
    public void payInsideTransaction(String id) {
        repo.insertOrder(id, "PENDING");       // connection đã bị giữ từ lúc BẮT ĐẦU transaction
        String r = partner.charge(id);          // ❌ chờ mạng trong khi vẫn giữ connection
        repo.updateStatus(id, r);
    }

    /** ✅ Hai transaction ngắn, gọi HTTP ở giữa — connection chỉ bị giữ vài ms mỗi lần. */
    public void payOutsideTransaction(String id) {
        tx.executeWithoutResult(s -> repo.insertOrder(id, "PENDING"));
        String r = partner.charge(id);
        tx.executeWithoutResult(s -> repo.updateStatus(id, r));
    }
}
