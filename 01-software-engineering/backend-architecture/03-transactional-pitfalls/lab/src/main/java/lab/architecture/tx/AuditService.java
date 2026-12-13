package lab.architecture.tx;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Cạm bẫy 3: propagation. */
public class AuditService {
    private final OrderRepository repo;

    public AuditService(OrderRepository repo) {
        this.repo = repo;
    }

    @Transactional                                     // REQUIRED (mặc định): tham gia transaction bên ngoài
    public void auditRequired(String msg) {
        repo.audit(msg);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)   // tạm dừng transaction ngoài, mở transaction MỚI (connection MỚI)
    public void auditRequiresNew(String msg) {
        repo.audit(msg);
    }

    @Transactional                                     // REQUIRED + ném exception → đánh dấu rollback-only transaction NGOÀI
    public void auditAndFail(String msg) {
        repo.audit(msg);
        throw new IllegalStateException("audit lỗi");
    }
}
