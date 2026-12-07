package com.lab.conc;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;

import static org.assertj.core.api.Assertions.assertThat;

class CasLabTest {

    @Test
    void casSpinCounterIsExactUnderHighContention() throws InterruptedException {
        CasCounterAndStackDemo.CasSpinCounter counter = new CasCounterAndStackDemo.CasSpinCounter();
        int threads = 8;
        int incrementsPerThread = 25_000;
        CountDownLatch startGate = new CountDownLatch(1);
        List<Thread> workers = new ArrayList<>(threads);

        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> {
                try {
                    startGate.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                for (int j = 0; j < incrementsPerThread; j++) {
                    counter.incrementAndGet();
                }
            });
            workers.add(t);
            t.start();
        }
        startGate.countDown();
        for (Thread t : workers) {
            t.join();
        }

        assertThat(counter.get()).isEqualTo(threads * incrementsPerThread);
        assertThat(counter.totalRetries()).isGreaterThan(0);
    }

    @Test
    void naiveTreiberStackCorruptsUnderAbaWhileStampedStackPreventsIt() throws InterruptedException {
        CasCounterAndStackDemo.AbaDemoResult result = CasCounterAndStackDemo.runAbaComparison();

        assertThat(result.naiveRemainingAfterAba())
                .as("Naive CAS erroneously sees reused node A and resets head back to popped node B")
                .containsExactly("B");

        assertThat(result.stampedRemainingAfterAba())
                .as("AtomicStampedReference rejects stale stamp, retries CAS, and pops A cleanly leaving empty stack")
                .isEmpty();
        assertThat(result.stampedRetriesObserved()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void longAdderAndAtomicReferenceStateSwapRemainExactConcurrently() throws InterruptedException {
        LongAdder adder = new LongAdder();
        AtomicReference<Integer> maxVersion = new AtomicReference<>(0);

        int threads = 8;
        int loops = 10_000;
        List<Thread> workers = new ArrayList<>(threads);
        for (int i = 0; i < threads; i++) {
            final int workerId = i + 1;
            Thread t = new Thread(() -> {
                for (int j = 1; j <= loops; j++) {
                    adder.increment();
                    if (j % 1_000 == 0) {
                        int candidate = workerId * j;
                        maxVersion.accumulateAndGet(candidate, Math::max);
                    }
                }
            });
            workers.add(t);
            t.start();
        }
        for (Thread t : workers) {
            t.join();
        }

        assertThat(adder.sum()).isEqualTo((long) threads * loops);
        assertThat(maxVersion.get()).isEqualTo(threads * loops);
    }
}
