package lab.architecture.ddd.solutions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;
import lab.architecture.ddd.domain.Money;
import lab.architecture.ddd.domain.OrderId;
import org.junit.jupiter.api.Test;

/** E6: luật "tổng nợ của khách không vượt hạn mức" trải trên nhiều đơn, nên cần aggregate giữ riêng con số đó. */
class CreditLimitSolutionTest {
    static final class CreditAccount {
        private final Money limit;
        private final Map<OrderId, Money> holds = new HashMap<>();

        CreditAccount(Money limit) { this.limit = limit; }

        void hold(OrderId order, Money amount) {
            if (holds.containsKey(order)) return; // event giao lại lần hai: không giữ thêm
            if (used().plus(amount).isGreaterThan(limit)) throw new IllegalStateException("vượt hạn mức nợ");
            holds.put(order, amount);
        }

        void release(OrderId order) { holds.remove(order); }

        Money used() { return holds.values().stream().reduce(Money.vnd(0), Money::plus); }
    }

    @Test
    void limitHoldsAcrossOrdersAndHoldIsIdempotent() {
        CreditAccount account = new CreditAccount(Money.vnd(100));
        account.hold(new OrderId("1"), Money.vnd(60));
        account.hold(new OrderId("1"), Money.vnd(60));
        assertThat(account.used()).isEqualTo(Money.vnd(60));
        assertThatThrownBy(() -> account.hold(new OrderId("2"), Money.vnd(50))).hasMessage("vượt hạn mức nợ");
        account.release(new OrderId("1"));
        account.hold(new OrderId("2"), Money.vnd(50));
        assertThat(account.used()).isEqualTo(Money.vnd(50));
    }
}
