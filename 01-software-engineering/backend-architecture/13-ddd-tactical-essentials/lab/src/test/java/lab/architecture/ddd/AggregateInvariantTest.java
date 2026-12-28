package lab.architecture.ddd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import lab.architecture.ddd.anemic.AnemicOrder;
import lab.architecture.ddd.domain.Money;
import lab.architecture.ddd.domain.Order;
import lab.architecture.ddd.domain.OrderId;
import lab.architecture.ddd.domain.OrderPlaced;
import lab.architecture.ddd.domain.Sku;
import org.junit.jupiter.api.Test;

class AggregateInvariantTest {
    private final Order order = new Order(new OrderId("DH-1"));

    @Test
    void anemicModelAcceptsNonsense() {
        AnemicOrder anemic = new AnemicOrder();
        anemic.setStatus("PLACED");            // đơn rỗng vẫn đặt được
        anemic.getLineAmounts().add(500_000L); // sửa đơn đã đặt, tổng không đổi theo
        assertThat(anemic.getTotal()).isZero();
    }

    @Test
    void aggregateRefusesInvalidStates() {
        assertThatThrownBy(order::place).hasMessage("đơn rỗng");
        order.addLine(new Sku("A"), Money.vnd(60_000_000), 1);
        assertThatThrownBy(() -> order.addLine(new Sku("B"), Money.vnd(50_000_000), 1)).hasMessage("vượt hạn mức đơn");
        assertThat(order.total()).isEqualTo(Money.vnd(60_000_000)); // lần thêm lỗi không để lại dấu vết
        order.place();
        assertThatThrownBy(() -> order.addLine(new Sku("C"), Money.vnd(1), 1)).hasMessageContaining("đã đặt");
    }

    @Test
    void placingRecordsOneEvent() {
        order.addLine(new Sku("A"), Money.vnd(20_000), 3);
        order.place();
        assertThat(order.pullEvents()).containsExactly(
                new OrderPlaced(new OrderId("DH-1"), Map.of(new Sku("A"), 3), Money.vnd(60_000)));
        assertThat(order.pullEvents()).isEmpty();
    }

    @Test
    void valueObjectsCompareByValueAndGuardCurrency() {
        assertThat(Money.vnd(100)).isEqualTo(Money.vnd(100));
        assertThatThrownBy(() -> Money.vnd(100).plus(new Money(1, "USD"))).isInstanceOf(IllegalArgumentException.class);
    }
}
