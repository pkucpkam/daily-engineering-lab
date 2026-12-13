package lab.performance.jmh;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Benchmark chỉ có nghĩa khi các phương án cho CÙNG kết quả — kiểm tra trước khi đo. */
class ConcatTest {

    @Test
    void allStrategiesProduceTheSameString() {
        for (int n : new int[]{0, 1, 10, 1000}) {
            List<String> items = new ArrayList<>();
            for (int i = 0; i < n; i++) items.add("item-" + i);
            String expected = Concat.plusInLoop(items);
            assertThat(Concat.builder(items)).isEqualTo(expected);
            assertThat(Concat.builderPresized(items)).isEqualTo(expected);
            assertThat(Concat.join(items)).isEqualTo(expected);
            assertThat(Concat.streamJoining(items)).isEqualTo(expected);
        }
    }
}
