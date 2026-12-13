package lab.architecture.tx;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HttpInsideTransactionTest {

    @Test
    void holdingAConnectionDuringHttpExhaustsThePool() throws Exception {
        try (var ctx = TxLabRunner.start()) {
            var inside = TxLabRunner.run(ctx, "inside", 8, PaymentService::payInsideTransaction);
            var outside = TxLabRunner.run(ctx, "outside", 8, PaymentService::payOutsideTransaction);
            System.out.println(inside + "\n" + outside);
            // 2 connection, mỗi transaction giữ ~300ms, timeout 250ms → chỉ lượt đầu (2 request) qua được
            assertThat(inside.failed()).isGreaterThanOrEqualTo(4);
            assertThat(outside.failed()).isZero();
            assertThat(outside.ok()).isEqualTo(8);
        }
    }
}
