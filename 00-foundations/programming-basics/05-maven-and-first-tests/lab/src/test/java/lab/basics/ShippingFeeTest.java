package lab.basics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ShippingFeeTest {

    @Test
    void firstKilogramCostsTheBaseFee() {
        long fee = ShippingFee.of(100_000, 1);

        assertThat(fee).isEqualTo(20_000);
    }

    /** Lỗi hay nằm ở ranh giới, nên thử ngay trước, đúng, và ngay sau. */
    @ParameterizedTest
    @CsvSource({"499999, 20000", "500000, 0", "500001, 0"})
    void ordersFromFiveHundredThousandShipFree(long orderTotal, long expectedFee) {
        assertThat(ShippingFee.of(orderTotal, 1)).isEqualTo(expectedFee);
    }

    @ParameterizedTest
    @CsvSource({"1, 20000", "2, 25000", "10, 65000"})
    void everyExtraKilogramCostsMore(int weightKg, long expectedFee) {
        assertThat(ShippingFee.of(100_000, weightKg)).isEqualTo(expectedFee);
    }

    @Test
    void impossibleInputIsRejected() {
        assertThatThrownBy(() -> ShippingFee.of(100_000, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ShippingFee.of(-1, 1)).isInstanceOf(IllegalArgumentException.class);
    }
}
