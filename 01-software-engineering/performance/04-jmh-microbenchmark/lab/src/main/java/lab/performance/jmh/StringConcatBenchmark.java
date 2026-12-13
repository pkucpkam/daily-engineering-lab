package lab.performance.jmh;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Benchmark ĐÚNG cách cho câu hỏi "nối chuỗi kiểu nào nhanh hơn":
 *  - input nằm trong @State (không phải hằng số → JIT không gập được),
 *  - kết quả được return (JMH đưa vào Blackhole → không bị loại bỏ dead code),
 *  - warmup + nhiều iteration + fork JVM riêng,
 *  - @Param quét nhiều kích thước: câu trả lời phụ thuộc n.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 1, jvmArgsAppend = {"-Xms1g", "-Xmx1g"})
public class StringConcatBenchmark {

    @Param({"10", "100", "1000"})
    public int size;

    private List<String> items;

    @Setup
    public void setup() {
        items = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            items.add("item-" + i);
        }
    }

    @Benchmark
    public String plusInLoop() {
        return Concat.plusInLoop(items);
    }

    @Benchmark
    public String builder() {
        return Concat.builder(items);
    }

    @Benchmark
    public String builderPresized() {
        return Concat.builderPresized(items);
    }

    @Benchmark
    public String join() {
        return Concat.join(items);
    }

    @Benchmark
    public String streamJoining() {
        return Concat.streamJoining(items);
    }
}
