package com.lab.conc;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ThreadPoolLabTest {

    @Test
    void unboundedQueueWithCore10Max100NeverCreatesEleventhThread() throws InterruptedException {
        List<ThreadPoolBehaviorVisualizer.SubmissionSnapshot> trace =
                ThreadPoolBehaviorVisualizer.runUnboundedFixedTrapDemo();

        assertThat(trace).hasSize(35);
        ThreadPoolBehaviorVisualizer.SubmissionSnapshot last = trace.get(trace.size() - 1);
        assertThat(last.largestPoolSize()).isEqualTo(10);
        assertThat(last.queueSize()).isEqualTo(25);
        assertThat(trace).allMatch(s -> "ACCEPTED".equals(s.status()));
    }

    @Test
    void boundedQueueFillsQueueFirstThenScalesToMaxThenRejects() throws InterruptedException {
        List<ThreadPoolBehaviorVisualizer.SubmissionSnapshot> trace =
                ThreadPoolBehaviorVisualizer.runBoundedScaleDemo();

        // core=2: tasks 1..2 accepted directly by core threads
        assertThat(trace.get(1).poolSize()).isEqualTo(2);
        assertThat(trace.get(1).queueSize()).isEqualTo(0);

        // tasks 3..6 fill ArrayBlockingQueue(4) before creating 3rd thread
        assertThat(trace.get(5).poolSize()).isEqualTo(2);
        assertThat(trace.get(5).queueSize()).isEqualTo(4);

        // tasks 7..9 scale up to maxPoolSize=5
        assertThat(trace.get(8).poolSize()).isEqualTo(5);
        assertThat(trace.get(8).queueSize()).isEqualTo(4);
        assertThat(trace.get(8).status()).isEqualTo("ACCEPTED");

        // tasks 10..12 rejected by AbortPolicy
        assertThat(trace.subList(9, 12)).allMatch(s -> "REJECTED".equals(s.status()));
    }

    @Test
    void rejectionPoliciesBehaveDistinctlyAndDiscardPoliciesCanHangFutures() throws InterruptedException {
        List<ThreadPoolBehaviorVisualizer.RejectionObservation> observations =
                ThreadPoolBehaviorVisualizer.compareRejectionPolicies();

        ThreadPoolBehaviorVisualizer.RejectionObservation callerRuns = observations.stream()
                .filter(o -> "CallerRunsPolicy".equals(o.policyName()))
                .findFirst().orElseThrow();
        ThreadPoolBehaviorVisualizer.RejectionObservation discard = observations.stream()
                .filter(o -> "DiscardPolicy".equals(o.policyName()))
                .findFirst().orElseThrow();
        ThreadPoolBehaviorVisualizer.RejectionObservation discardOldest = observations.stream()
                .filter(o -> "DiscardOldestPolicy".equals(o.policyName()))
                .findFirst().orElseThrow();

        assertThat(callerRuns.callerExecutedTask()).isTrue();
        assertThat(discard.orphanFutureTimedOut()).isTrue();
        assertThat(discardOldest.orphanFutureTimedOut()).isTrue();
    }
}
