package lab.architecture.jpa;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class FetchingTest extends JpaLabBase {

    @Test
    void nPlusOne() {
        long sql = sqlCount(() -> em.createQuery("from PurchaseOrder", PurchaseOrder.class).getResultList()
                .forEach(o -> o.getCustomer().getName()));
        System.out.println("N+1: " + sql + " câu SQL");
        assertThat(sql).isEqualTo(21); // 1 + 20 khách
    }

    @Test
    void joinFetch() {
        long sql = sqlCount(() -> em.createQuery("from PurchaseOrder o join fetch o.customer", PurchaseOrder.class)
                .getResultList().forEach(o -> o.getCustomer().getName()));
        System.out.println("join fetch: " + sql + " câu SQL");
        assertThat(sql).isEqualTo(1);
    }

    @Test
    void projectionLoadsNoEntity() {
        long sql = sqlCount(() -> {
            List<OrderSummary> page = em.createQuery("""
                    select new lab.architecture.jpa.OrderSummary(o.id, c.name, o.status, count(l))
                    from PurchaseOrder o join o.customer c left join o.lines l
                    group by o.id, c.name, o.status order by o.id""", OrderSummary.class)
                    .setMaxResults(5).getResultList();
            assertThat(page).hasSize(5).allMatch(row -> row.lineCount() == 3);
        });
        assertThat(sql).isEqualTo(1);
        assertThat(stats.getEntityLoadCount()).isZero();
    }

    @Test
    void collectionFetchWithPagingLoadsWholeTable() {
        // Hibernate cảnh báo HHH90003004 trong log rồi cắt trang TRONG BỘ NHỚ
        sqlCount(() -> {
            List<PurchaseOrder> page = em.createQuery(
                    "from PurchaseOrder o join fetch o.lines order by o.id", PurchaseOrder.class)
                    .setMaxResults(5).getResultList();
            assertThat(page).hasSize(5);
        });
        System.out.println("Trang 5 đơn, entity đã nạp: " + stats.getEntityLoadCount());
        assertThat(stats.getEntityLoadCount()).isEqualTo(80); // 20 đơn + 60 dòng, dù chỉ cần 5 đơn
    }

    @Test
    void twoStepPagingLoadsOnlyThePage() {
        long sql = sqlCount(() -> {
            List<Long> ids = em.createQuery("select o.id from PurchaseOrder o order by o.id", Long.class)
                    .setMaxResults(5).getResultList();
            List<PurchaseOrder> page = em.createQuery(
                    "from PurchaseOrder o join fetch o.lines where o.id in :ids order by o.id", PurchaseOrder.class)
                    .setParameter("ids", ids).getResultList();
            assertThat(page).hasSize(5);
        });
        assertThat(sql).isEqualTo(2);
        assertThat(stats.getEntityLoadCount()).isEqualTo(20); // 5 đơn + 15 dòng
    }
}
