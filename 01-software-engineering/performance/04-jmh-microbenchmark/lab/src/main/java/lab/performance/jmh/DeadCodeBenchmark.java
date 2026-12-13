package lab.performance.jmh;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;

import java.util.concurrent.TimeUnit;

/**
 * Dựa trên JMHSample_08_DeadCode và JMHSample_10_ConstantFold.
 * Phép tính chính: {@link NaiveTiming#mix(long)} — Java thuần, không side effect → C2 thấy được toàn bộ
 * và loại bỏ được nếu kết quả không ai dùng.
 * Thêm hai biến thể Math.log để thấy: CÓ bị loại bỏ hay không phụ thuộc chi tiết JIT (intrinsic, phiên bản JDK)
 * — đó chính là lý do không được đoán, phải đo bằng công cụ đúng.
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class DeadCodeBenchmark {

    private long x = 0x1234_5678_9abcL;          // field không final: JIT phải đọc nó mỗi lần
    private static final long CONST = 0x1234_5678_9abcL;   // hằng số: JIT có thể tính sẵn
    private double d = Math.PI;

    @Benchmark
    public void baseline() {
        // không làm gì: chi phí khung benchmark
    }

    @Benchmark
    public void mixWrong() {
        NaiveTiming.mix(x);                      // ❌ kết quả bị bỏ → C2 xóa phép tính
    }

    @Benchmark
    public long mixRight() {
        return NaiveTiming.mix(x);               // ✅ return → JMH tiêu thụ kết quả (Blackhole)
    }

    @Benchmark
    public void mixBlackhole(Blackhole bh) {
        bh.consume(NaiveTiming.mix(x));          // ✅ dùng khi một benchmark sinh nhiều giá trị
    }

    @Benchmark
    public long mixConstantFolded() {
        return NaiveTiming.mix(CONST);           // ❌ input là hằng số → C2 tính sẵn lúc compile
    }

    @Benchmark
    public void logWrong() {
        Math.log(d);                             // ❓ có bị xóa không? phụ thuộc intrinsic của JDK
    }

    @Benchmark
    public double logRight() {
        return Math.log(d);
    }
}
