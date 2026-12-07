package com.lab.conc;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * JMH microbenchmark comparing AtomicLong, LongAdder, and synchronized counter
 * across contention levels (thread count configured dynamically via JMH OptionsBuilder).
 */
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Warmup(iterations = 2, time = 400, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 3, time = 500, timeUnit = TimeUnit.MILLISECONDS)
@Fork(1)
@State(Scope.Benchmark)
public class CounterJmhBenchmark {

    private AtomicLong atomicLong;
    private LongAdder longAdder;
    private final Object lock = new Object();
    private long synchronizedCounter;

    @Setup
    public void setup() {
        atomicLong = new AtomicLong(0);
        longAdder = new LongAdder();
        synchronizedCounter = 0;
    }

    @Benchmark
    public long atomicLongIncrement() {
        return atomicLong.incrementAndGet();
    }

    @Benchmark
    public void longAdderIncrement() {
        longAdder.increment();
    }

    @Benchmark
    public long synchronizedIncrement() {
        synchronized (lock) {
            return ++synchronizedCounter;
        }
    }
}
