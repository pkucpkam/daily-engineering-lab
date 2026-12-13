package lab.architecture.tx;

import org.springframework.transaction.annotation.Transactional;

public class CheckoutService {
    private final OrderRepository repo;
    private final AuditService audit;

    public CheckoutService(OrderRepository repo, AuditService audit) {
        this.repo = repo;
        this.audit = audit;
    }

    /** Ghi audit rồi thất bại: audit nào còn lại sau rollback? */
    @Transactional
    public void checkoutAndFail(String id) {
        repo.insertOrder(id, "NEW");
        audit.auditRequired(id + " required");
        audit.auditRequiresNew(id + " requires_new");
        throw new IllegalStateException("thanh toán lỗi");
    }

    /** Bắt exception của method REQUIRED bên trong — tưởng là "nuốt lỗi rồi commit"… */
    @Transactional
    public void checkoutSwallowingInnerFailure(String id) {
        repo.insertOrder(id, "NEW");
        try {
            audit.auditAndFail(id + " inner");
        } catch (IllegalStateException ignored) {
            // ❌ transaction đã bị đánh dấu rollback-only khi exception đi qua proxy của auditAndFail
        }
    }
}
