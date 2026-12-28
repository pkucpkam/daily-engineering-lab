package lab.architecture.jpa.solutions;

import static org.assertj.core.api.Assertions.assertThat;

import lab.architecture.jpa.JpaLabBase;
import lab.architecture.jpa.PurchaseOrder;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** E6: giữ nguyên code gây N+1, chỉ đổi cấu hình. */
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:batchfetch;DB_CLOSE_DELAY=-1",
        "spring.jpa.properties.hibernate.default_batch_fetch_size=10"})
class BatchFetchSolutionTest extends JpaLabBase {
    @Test
    void batchFetchTurnsNPlusOneIntoNOverTen() {
        long sql = sqlCount(() -> em.createQuery("from PurchaseOrder", PurchaseOrder.class).getResultList()
                .forEach(o -> o.getCustomer().getName()));
        System.out.println("batch fetch 10: " + sql + " câu SQL");
        assertThat(sql).isEqualTo(3); // 1 + 20/10
    }
}
