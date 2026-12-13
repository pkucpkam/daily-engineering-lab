package lab.performance.queueing.solutions;

import lab.performance.queueing.HiddenQueues;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * E6: số thread tối thiểu để DB pool luôn bận. Little cho tầng thread:
 * L_thread = λ_max × W_thread = (20 conn / 10ms) × (2ms CPU + 10ms DB) = 2.000/s × 12ms = 24.
 */
class ThreadSizingSolutionTest {

    @Test
    void twentyFourThreadsSaturateTwentyConnections() {
        double belowNeeded = HiddenQueues.simulate(10_000, 20, 20, 2, 10).throughputPerSec();
        double exactlyNeeded = HiddenQueues.simulate(10_000, 24, 20, 2, 10).throughputPerSec();
        double wayMore = HiddenQueues.simulate(10_000, 200, 20, 2, 10).throughputPerSec();

        System.out.printf("20 thread: %.0f req/s, 24 thread: %.0f req/s, 200 thread: %.0f req/s%n",
                belowNeeded, exactlyNeeded, wayMore);
        assertThat(belowNeeded).isLessThan(1_700);
        assertThat(exactlyNeeded).isGreaterThan(1_950);
        // từ 24 lên 200 thread: throughput gần như không đổi — thêm thread chỉ thêm người xếp hàng
        assertThat(wayMore / exactlyNeeded).isBetween(0.98, 1.03);
    }
}
