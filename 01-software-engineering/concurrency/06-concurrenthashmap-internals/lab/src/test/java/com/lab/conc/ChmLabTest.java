package com.lab.conc;

import org.junit.jupiter.api.Test;

import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChmLabTest {

    @Test
    void collidingSameBinRecursiveComputeIfAbsentThrowsIllegalStateInJdk21() {
        ChmBenchmarkAndPitfalls.RecursiveUpdateOutcome outcome =
                ChmBenchmarkAndPitfalls.reproduceSameThreadRecursiveComputeIfAbsent();

        assertThat(outcome.hashAa()).isEqualTo(outcome.hashBb()).isEqualTo(2112);
        assertThat(outcome.exceptionClass()).isEqualTo("IllegalStateException");
        assertThat(outcome.exceptionMessage()).contains("Recursive update");
    }

    @Test
    void concurrentHashMapRejectsNullKeysAndValues() {
        ConcurrentHashMap<String, String> chm = new ConcurrentHashMap<>();
        assertThatThrownBy(() -> chm.put(null, "val")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> chm.put("key", null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> chm.get(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void concurrentHashMapReadsOutperformOrCompleteCleanlyUnderMixedLoad() throws InterruptedException {
        var results = ChmBenchmarkAndPitfalls.compareChmVsSynchronizedMap(8, 50_000);
        assertThat(results).hasSize(4);
        assertThat(results).allMatch(r -> r.elapsedMs() >= 0);
    }
}
