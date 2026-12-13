package lab.performance.jmh.solutions;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * Lời giải E8. Nằm trong src/main (không phải lab/solutions/) vì benchmark JMH phải đi qua annotation processor
 * của source chính để vào target/benchmarks.jar.
 * Chạy: java -jar target/benchmarks.jar CounterContention -t 1   (rồi -t 4, -t 16)
 */
@State(Scope.Benchmark)                 // MỘT counter dùng chung cho mọi thread → tranh chấp thật
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class CounterContentionBenchmark {

    private final AtomicLong atomic = new AtomicLong();
    private final LongAdder adder = new LongAdder();

    @Benchmark
    public long atomicLong() {
        return atomic.incrementAndGet();    // mọi thread CAS trên cùng một cache line
    }

    @Benchmark
    public void longAdder() {
        adder.increment();                  // tranh chấp → tách ra nhiều Cell, mỗi thread một ô
    }
}
