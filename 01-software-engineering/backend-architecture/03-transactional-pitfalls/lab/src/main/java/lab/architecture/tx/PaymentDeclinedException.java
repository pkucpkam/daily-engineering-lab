package lab.architecture.tx;

/** Checked exception nghiệp vụ — mặc định @Transactional KHÔNG rollback cho loại này. */
public class PaymentDeclinedException extends Exception {
    public PaymentDeclinedException(String message) {
        super(message);
    }
}
