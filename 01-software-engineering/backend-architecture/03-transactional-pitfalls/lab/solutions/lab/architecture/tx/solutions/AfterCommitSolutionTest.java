package lab.architecture.tx.solutions;

import lab.architecture.tx.OrderRepository;
import lab.architecture.tx.TxLabApp;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Lời giải E7 — gửi email/gọi đối tác CHỈ khi transaction đã commit.
 * Gửi trong transaction: nếu sau đó rollback, khách vẫn nhận email "đặt hàng thành công" cho đơn không tồn tại.
 */
class AfterCommitSolutionTest {

    record OrderPlaced(String id) {
    }

    static final List<String> SENT = new CopyOnWriteArrayList<>();

    static class Mailer {
        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        public void onPlaced(OrderPlaced e) {
            SENT.add("email cho đơn " + e.id());     // chạy sau commit, NGOÀI transaction (connection đã trả về pool)
        }
    }

    static class PlaceOrder {
        private final OrderRepository repo;
        private final ApplicationEventPublisher events;

        PlaceOrder(OrderRepository repo, ApplicationEventPublisher events) {
            this.repo = repo;
            this.events = events;
        }

        @Transactional
        public void place(String id, boolean failAfter) {
            repo.insertOrder(id, "NEW");
            events.publishEvent(new OrderPlaced(id));    // chỉ "xếp hàng" — chưa gửi
            if (failAfter) throw new IllegalStateException("lỗi sau khi publish");
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class Extra {
        @Bean
        Mailer mailer() {
            return new Mailer();
        }

        @Bean
        PlaceOrder placeOrder(OrderRepository repo, ApplicationEventPublisher events) {
            return new PlaceOrder(repo, events);
        }
    }

    @Test
    void emailOnlyAfterCommit() {
        SENT.clear();
        new ApplicationContextRunner()
                .withUserConfiguration(TxLabApp.class, Extra.class)
                .withPropertyValues("spring.datasource.url=jdbc:h2:mem:aftercommit")
                .run(ctx -> {
                    PlaceOrder svc = ctx.getBean(PlaceOrder.class);
                    svc.place("ok-1", false);
                    assertThatThrownBy(() -> svc.place("bad-1", true)).isInstanceOf(IllegalStateException.class);

                    assertThat(SENT).containsExactly("email cho đơn ok-1");          // bad-1 rollback → không email
                    assertThat(ctx.getBean(OrderRepository.class).countOrders("bad-1")).isZero();
                });
    }
}
