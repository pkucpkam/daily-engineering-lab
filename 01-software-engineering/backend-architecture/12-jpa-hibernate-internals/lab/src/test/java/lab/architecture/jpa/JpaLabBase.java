package lab.architecture.jpa;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.util.function.Supplier;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Mỗi test tự mở transaction bằng TransactionTemplate để ranh giới persistence context hiện rõ. */
@SpringBootTest(classes = JpaLabApp.class)
public abstract class JpaLabBase {
    @Autowired protected EntityManager em;
    @Autowired EntityManagerFactory emf;
    @Autowired PlatformTransactionManager txManager;
    protected Statistics stats;
    protected TransactionTemplate tx;

    @BeforeEach
    void seed() {
        tx = new TransactionTemplate(txManager);
        stats = emf.unwrap(SessionFactory.class).getStatistics();
        tx.executeWithoutResult(s -> {
            em.createQuery("delete from OrderLine").executeUpdate();
            em.createQuery("delete from PurchaseOrder").executeUpdate();
            em.createQuery("delete from Customer").executeUpdate();
            for (int i = 0; i < 20; i++) { // 20 đơn, mỗi đơn một khách riêng, 3 dòng hàng
                Customer customer = new Customer("KH-" + i);
                em.persist(customer);
                PurchaseOrder order = new PurchaseOrder(customer);
                for (int l = 0; l < 3; l++) order.addLine("SKU-" + l, 1);
                em.persist(order);
            }
        });
        stats.clear();
    }

    /** Chạy trong một transaction, trả về số câu SQL được chuẩn bị (batch tính là một). */
    protected long sqlCount(Runnable work) {
        stats.clear();
        tx.executeWithoutResult(s -> work.run());
        return stats.getPrepareStatementCount();
    }

    protected <R> R inTx(Supplier<R> work) { return tx.execute(s -> work.get()); }

    protected Long anyOrderId() {
        return inTx(() -> em.createQuery("select min(o.id) from PurchaseOrder o", Long.class).getSingleResult());
    }
}
