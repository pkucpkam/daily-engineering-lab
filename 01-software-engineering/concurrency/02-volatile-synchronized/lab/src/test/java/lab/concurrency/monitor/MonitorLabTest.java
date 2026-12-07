package lab.concurrency.monitor;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class MonitorLabTest {

    @Test
    void volatileCounterStillLosesUpdatesWhileSynchronizedAndAtomicAreExact() throws Exception {
        FourWayCounterBenchmark bench = new FourWayCounterBenchmark();
        int threads = 8;
        int perThread = 100_000;
        long expected = (long) threads * perThread;

        var volatileRes = bench.runVolatile(threads, perThread);
        var syncRes = bench.runSynchronized(threads, perThread);
        var atomicRes = bench.runAtomicLong(threads, perThread);

        assertThat(volatileRes.actual()).isLessThan(expected);
        assertThat(syncRes.actual()).isEqualTo(expected);
        assertThat(atomicRes.actual()).isEqualTo(expected);
    }

    @Test
    void staticSynchronizedLocksClassObjectSeparatelyFromInstanceLock() throws Exception {
        StaticVsInstanceLockDemo instance = new StaticVsInstanceLockDemo();
        assertThat(instance.outerReentrant(10)).isEqualTo(10);

        CountDownLatch staticEntered = new CountDownLatch(1);
        CountDownLatch instanceEntered = new CountDownLatch(1);
        boolean[] bothInsideSimultaneously = {false};

        Thread t = new Thread(() -> {
            try {
                bothInsideSimultaneously[0] = StaticVsInstanceLockDemo.holdStaticClassLockAndAwait(
                        staticEntered, instanceEntered);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        t.start();
        staticEntered.await();
        instance.enterInstanceLock(instanceEntered);
        t.join(2000);

        assertThat(bothInsideSimultaneously[0]).isTrue();
    }

    @Test
    void boundedBufferHandlesMultiProducerMultiConsumerWithoutDeadlockOrLostItems() throws Exception {
        BoundedBufferWaitNotify<Integer> buf = new BoundedBufferWaitNotify<>(4);
        AtomicInteger total = new AtomicInteger();
        List<Thread> threads = new ArrayList<>();

        for (int i = 0; i < 4; i++) {
            threads.add(new Thread(() -> {
                try {
                    for (int k = 0; k < 250; k++) {
                        buf.put(1);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
            threads.add(new Thread(() -> {
                try {
                    for (int k = 0; k < 250; k++) {
                        total.addAndGet(buf.take());
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }
        threads.forEach(Thread::start);
        for (Thread t : threads) {
            t.join(5000);
        }
        assertThat(total.get()).isEqualTo(1_000);
        assertThat(buf.size()).isZero();
    }
}
