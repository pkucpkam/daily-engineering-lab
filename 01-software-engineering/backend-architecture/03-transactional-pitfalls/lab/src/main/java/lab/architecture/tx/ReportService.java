package lab.architecture.tx;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Cạm bẫy 4: readOnly là GỢI Ý cho transaction manager / driver / DB, không phải cơ chế bảo vệ của Spring. */
public class ReportService {
    private final OrderRepository repo;

    public ReportService(OrderRepository repo) {
        this.repo = repo;
    }

    @Transactional(readOnly = true)
    public boolean isReadOnlyFlagSet() {
        return TransactionSynchronizationManager.isCurrentTransactionReadOnly();
    }

    @Transactional(readOnly = true)
    public void writeInsideReadOnly(String id) {
        repo.insertOrder(id, "NEW");
    }
}
