package com.lab.conc;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicStampedReference;
import java.util.concurrent.atomic.LongAdder;

/**
 * Demonstrates CAS spin retries, ABA corruption on pooled Treiber stack nodes,
 * and AtomicStampedReference defense against ABA.
 */
public final class CasCounterAndStackDemo {

    private CasCounterAndStackDemo() {
    }

    /**
     * Explicit CAS spin-loop counter tracking total retries across contending threads.
     */
    public static final class CasSpinCounter {
        private final AtomicLong value = new AtomicLong(0);
        private final LongAdder casRetries = new LongAdder();

        public long incrementAndGet() {
            long current;
            long next;
            do {
                current = value.get();
                next = current + 1;
                if (value.compareAndSet(current, next)) {
                    return next;
                }
                casRetries.increment();
            } while (true);
        }

        public long get() {
            return value.get();
        }

        public long totalRetries() {
            return casRetries.sum();
        }
    }

    public static final class Node<T> {
        public final T value;
        public Node<T> next;

        public Node(T value) {
            this.value = value;
        }
    }

    /**
     * Lock-free Treiber stack vulnerable to ABA when a pooled Node instance is reused.
     */
    public static final class NaiveTreiberStack<T> {
        private final AtomicReference<Node<T>> head = new AtomicReference<>();

        public void pushNode(Node<T> node) {
            Node<T> oldHead;
            do {
                oldHead = head.get();
                node.next = oldHead;
            } while (!head.compareAndSet(oldHead, node));
        }

        public Node<T> popNodeWithHook(Runnable beforeCasHook) {
            Node<T> oldHead;
            Node<T> newHead;
            do {
                oldHead = head.get();
                if (oldHead == null) {
                    return null;
                }
                newHead = oldHead.next;
                if (beforeCasHook != null) {
                    beforeCasHook.run();
                }
            } while (!head.compareAndSet(oldHead, newHead));
            return oldHead;
        }

        public List<T> snapshotValues() {
            List<T> values = new ArrayList<>();
            Node<T> cur = head.get();
            int guard = 0;
            while (cur != null && guard++ < 16) {
                values.add(cur.value);
                cur = cur.next;
            }
            return values;
        }
    }

    /**
     * ABA-safe Treiber stack pairing each head reference with a monotonic version stamp.
     */
    public static final class StampedTreiberStack<T> {
        private final AtomicStampedReference<Node<T>> head = new AtomicStampedReference<>(null, 0);

        public void pushNode(Node<T> node) {
            int[] stampHolder = new int[1];
            Node<T> oldHead;
            do {
                oldHead = head.get(stampHolder);
                node.next = oldHead;
            } while (!head.compareAndSet(oldHead, node, stampHolder[0], stampHolder[0] + 1));
        }

        public PopAttemptResult<T> popNodeWithHook(Runnable beforeCasHook) {
            int[] stampHolder = new int[1];
            int retries = 0;
            while (true) {
                Node<T> oldHead = head.get(stampHolder);
                int seenStamp = stampHolder[0];
                if (oldHead == null) {
                    return new PopAttemptResult<>(null, retries);
                }
                Node<T> newHead = oldHead.next;
                if (beforeCasHook != null && retries == 0) {
                    beforeCasHook.run();
                }
                if (head.compareAndSet(oldHead, newHead, seenStamp, seenStamp + 1)) {
                    return new PopAttemptResult<>(oldHead, retries);
                }
                retries++;
            }
        }

        public List<T> snapshotValues() {
            List<T> values = new ArrayList<>();
            Node<T> cur = head.getReference();
            int guard = 0;
            while (cur != null && guard++ < 16) {
                values.add(cur.value);
                cur = cur.next;
            }
            return values;
        }
    }

    public record PopAttemptResult<T>(Node<T> popped, int retries) {
    }

    public record AbaDemoResult(
            List<String> naiveRemainingAfterAba,
            List<String> stampedRemainingAfterAba,
            int stampedRetriesObserved) {
    }

    /**
     * Runs identical ABA thread interleaving against both NaiveTreiberStack and StampedTreiberStack.
     *
     * Initial stack: top -> [A] -> [B]
     * T1 reads oldHead=A, newHead=B, pauses right before CAS.
     * T2 pops A, pops B, pushes pooled A back (stack is now just [A]).
     * T1 resumes CAS(A -> B):
     * - Naive CAS succeeds (corrupts stack back to resurrected [B]!).
     * - Stamped CAS fails because stamp changed, retries, and leaves stack empty [].
     */
    public static AbaDemoResult runAbaComparison() throws InterruptedException {
        // 1. Naive stack scenario
        NaiveTreiberStack<String> naive = new NaiveTreiberStack<>();
        Node<String> naiveB = new Node<>("B");
        Node<String> naiveA = new Node<>("A");
        naive.pushNode(naiveB);
        naive.pushNode(naiveA);

        CountDownLatch naiveT1Paused = new CountDownLatch(1);
        CountDownLatch naiveT2Finished = new CountDownLatch(1);

        Thread naiveT1 = new Thread(() -> naive.popNodeWithHook(() -> {
            naiveT1Paused.countDown();
            awaitQuietly(naiveT2Finished);
        }), "naive-t1");

        naiveT1.start();
        naiveT1Paused.await();

        Node<String> reusedA = naive.popNodeWithHook(null);
        naive.popNodeWithHook(null); // pops naiveB!
        naive.pushNode(reusedA);     // stack logically only has [A] now!
        naiveT2Finished.countDown();
        naiveT1.join();

        // 2. Stamped stack scenario (exact same node reuse & interleaving)
        StampedTreiberStack<String> stamped = new StampedTreiberStack<>();
        Node<String> stampedB = new Node<>("B");
        Node<String> stampedA = new Node<>("A");
        stamped.pushNode(stampedB);
        stamped.pushNode(stampedA);

        CountDownLatch stampedT1Paused = new CountDownLatch(1);
        CountDownLatch stampedT2Finished = new CountDownLatch(1);
        final int[] observedRetries = new int[1];

        Thread stampedT1 = new Thread(() -> {
            PopAttemptResult<String> res = stamped.popNodeWithHook(() -> {
                stampedT1Paused.countDown();
                awaitQuietly(stampedT2Finished);
            });
            observedRetries[0] = res.retries();
        }, "stamped-t1");

        stampedT1.start();
        stampedT1Paused.await();

        Node<String> stampedReusedA = stamped.popNodeWithHook(null).popped();
        stamped.popNodeWithHook(null); // pops stampedB
        stamped.pushNode(stampedReusedA); // stack now [A], stamp incremented 3 times!
        stampedT2Finished.countDown();
        stampedT1.join();

        return new AbaDemoResult(
                naive.snapshotValues(),
                stamped.snapshotValues(),
                observedRetries[0]);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
