package lab.architecture.jpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.FlushModeType;
import jakarta.persistence.OptimisticLockException;
import org.hibernate.LazyInitializationException;
import org.junit.jupiter.api.Test;

class PersistenceContextTest extends JpaLabBase {

    @Test
    void sameIdGivesSameObjectAndOneSelect() {
        Long id = anyOrderId();
        long sql = sqlCount(() -> {
            PurchaseOrder a = em.find(PurchaseOrder.class, id);
            PurchaseOrder b = em.find(PurchaseOrder.class, id);
            assertThat(a).isSameAs(b);
        });
        assertThat(sql).isEqualTo(1);
    }

    @Test
    void changeIsSavedWithoutCallingSave() {
        Long id = anyOrderId();
        long sql = sqlCount(() -> em.find(PurchaseOrder.class, id).approve()); // không save(), không merge()
        assertThat(sql).isEqualTo(2); // SELECT + UPDATE
        assertThat(inTx(() -> em.find(PurchaseOrder.class, id).getStatus())).isEqualTo("APPROVED");
    }

    @Test
    void queryTriggersFlushOfPendingChanges() {
        Long id = anyOrderId();
        tx.executeWithoutResult(s -> {
            em.find(PurchaseOrder.class, id).approve();
            Long approved = em.createQuery("select count(o) from PurchaseOrder o where o.status = 'APPROVED'", Long.class)
                    .getSingleResult();
            assertThat(approved).isEqualTo(1); // Hibernate đã UPDATE trước khi SELECT
            assertThat(stats.getFlushCount()).isEqualTo(1);
        });
    }

    @Test
    void commitFlushModeReadsStaleData() {
        Long id = anyOrderId();
        tx.executeWithoutResult(s -> {
            em.setFlushMode(FlushModeType.COMMIT);
            em.find(PurchaseOrder.class, id).approve();
            Long approved = em.createQuery("select count(o) from PurchaseOrder o where o.status = 'APPROVED'", Long.class)
                    .getSingleResult();
            assertThat(approved).isZero(); // nhanh hơn, nhưng query không thấy thay đổi của chính mình
        });
    }

    @Test
    void bulkUpdateBypassesPersistenceContext() {
        Long id = anyOrderId();
        tx.executeWithoutResult(s -> {
            PurchaseOrder order = em.find(PurchaseOrder.class, id);
            em.createQuery("update PurchaseOrder o set o.status = 'CANCELLED'").executeUpdate();
            assertThat(order.getStatus()).isEqualTo("NEW");                          // object cũ
            assertThat(em.find(PurchaseOrder.class, id).getStatus()).isEqualTo("NEW"); // find cũng trả object cũ
            em.refresh(order);
            assertThat(order.getStatus()).isEqualTo("CANCELLED");
        });
    }

    @Test
    void lazyOutsideTransactionFails() {
        Long id = anyOrderId();
        PurchaseOrder detached = inTx(() -> em.find(PurchaseOrder.class, id));
        assertThat(detached.getCustomer().getId()).isNotNull(); // id nằm sẵn trong proxy, không cần SQL
        assertThatThrownBy(() -> detached.getCustomer().getName()).isInstanceOf(LazyInitializationException.class);
        assertThatThrownBy(() -> detached.getLines().size()).isInstanceOf(LazyInitializationException.class);
    }

    @Test
    void mergingStaleDetachedEntityIsRejectedByVersion() {
        Long id = anyOrderId();
        PurchaseOrder staleCopy = inTx(() -> em.find(PurchaseOrder.class, id));
        tx.executeWithoutResult(s -> em.find(PurchaseOrder.class, id).approve()); // người khác sửa trước
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> em.merge(staleCopy)))
                // Gọi EntityManager trực tiếp nên nhận exception của JPA. Qua repository Spring Data,
                // nó được dịch thành ObjectOptimisticLockingFailureException.
                .isInstanceOf(OptimisticLockException.class);
    }
}
