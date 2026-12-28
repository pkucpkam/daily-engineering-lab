package lab.architecture.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import org.hibernate.Session;
import org.junit.jupiter.api.Test;

class BatchingTest extends JpaLabBase {

    @Test
    void identityDisablesInsertBatching() {
        long sql = sqlCount(() -> {
            for (int i = 0; i < 1000; i++) em.persist(new AuditIdentity("m" + i));
        });
        System.out.println("IDENTITY, 1000 dòng: " + sql + " statement");
        assertThat(sql).isEqualTo(1000);
    }

    @Test
    void sequenceAllowsInsertBatching() {
        long sql = sqlCount(() -> {
            for (int i = 0; i < 1000; i++) em.persist(new AuditSequence("m" + i));
        });
        System.out.println("SEQUENCE, 1000 dòng: " + sql + " statement");
        assertThat(sql).isLessThan(60); // ~21 lần gọi sequence (allocationSize=50) + 1 câu INSERT dùng lại cho 20 batch
    }

    @Test
    void persistenceContextGrowsUntilCleared() {
        tx.executeWithoutResult(s -> {
            for (int i = 0; i < 1000; i++) em.persist(new AuditSequence("m" + i));
            assertThat(managed()).isEqualTo(1000);
        });
        tx.executeWithoutResult(s -> {
            int peak = 0;
            for (int i = 1; i <= 1000; i++) {
                em.persist(new AuditSequence("m" + i));
                peak = Math.max(peak, managed());
                if (i % 50 == 0) { em.flush(); em.clear(); } // flush TRƯỚC clear, ngược lại là mất dữ liệu
            }
            assertThat(peak).isEqualTo(50);
        });
    }

    private int managed() { return em.unwrap(Session.class).getStatistics().getEntityCount(); }
}
