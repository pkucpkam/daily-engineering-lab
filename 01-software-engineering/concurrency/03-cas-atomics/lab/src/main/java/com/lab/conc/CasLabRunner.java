package com.lab.conc;

import org.openjdk.jmh.results.RunResult;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import org.openjdk.jmh.runner.options.VerboseMode;

import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Runs both deterministic CAS/ABA demonstrations and real JMH throughput benchmarks
 * for 1, 8, and 32 threads.
 */
public final class CasLabRunner {

    private CasLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=== CONC-03: CAS, Atomic* & LongAdder Lab ===");
        System.out.printf("CPU cores: %d | Java: %s%n%n",
                Runtime.getRuntime().availableProcessors(),
                System.getProperty("java.version"));

        runCasSpinSection();
        runAbaSection();
        runJmhSuite();
    }

    private static void runCasSpinSection() throws InterruptedException {
        CasCounterAndStackDemo.CasSpinCounter counter = new CasCounterAndStackDemo.CasSpinCounter();
        int threads = 8;
        int perThread = 50_000;
        List<Thread> workers = new ArrayList<>(threads);
        long startNs = System.nanoTime();
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> {
                for (int j = 0; j < perThread; j++) {
                    counter.incrementAndGet();
                }
            }, "cas-spin-" + i);
            workers.add(t);
            t.start();
        }
        for (Thread t : workers) {
            t.join();
        }
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
        System.out.printf("[1] CAS Spin Counter (8 threads x 50,000): final=%,d | retries=%,d | %d ms%n%n",
                counter.get(), counter.totalRetries(), elapsedMs);
    }

    private static void runAbaSection() throws InterruptedException {
        CasCounterAndStackDemo.AbaDemoResult aba = CasCounterAndStackDemo.runAbaComparison();
        System.out.println("[2] Treiber Stack ABA Problem (pooled Node A & B):");
        System.out.println("  Naive CAS remaining nodes after ABA  : " + aba.naiveRemainingAfterAba()
                + "  <-- BUG: popped node B resurrected!");
        System.out.println("  Stamped CAS remaining nodes after ABA: " + aba.stampedRemainingAfterAba()
                + "  (stale stamp rejected; CAS retries=" + aba.stampedRetriesObserved() + ")\n");
    }

    private static void runJmhSuite() throws RunnerException {
        ensureCompleteClasspathForForkedJmh();
        int[] threadCounts = {1, 8, 32};
        System.out.println("[3] JMH Throughput Benchmark (ops/us, higher is better):");
        System.out.printf("%-8s | %-22s | %14s | %12s%n", "Threads", "Benchmark", "Throughput", "Error (+/-)");
        System.out.println("-".repeat(66));

        for (int threads : threadCounts) {
            Options opt = new OptionsBuilder()
                    .include(CounterJmhBenchmark.class.getSimpleName())
                    .threads(threads)
                    .verbosity(VerboseMode.SILENT)
                    .build();
            Collection<RunResult> results = new Runner(opt).run();
            for (RunResult r : results) {
                String name = r.getPrimaryResult().getLabel();
                double score = r.getPrimaryResult().getScore();
                double err = r.getPrimaryResult().getScoreError();
                System.out.printf(Locale.US, "%-8d | %-22s | %10.2f/us  | %10.2f%n",
                        threads, name, score, err);
            }
        }
    }

    /**
     * When started via mvn exec:java, java.class.path points only to Maven's launcher JAR.
     * Reconstruct the full classpath from URLClassLoader so JMH forked JVMs find target/classes + JMH jars.
     */
    private static void ensureCompleteClasspathForForkedJmh() {
        ClassLoader cl = CasLabRunner.class.getClassLoader();
        if (cl instanceof URLClassLoader urlCl) {
            List<String> entries = new ArrayList<>();
            for (URL url : urlCl.getURLs()) {
                try {
                    entries.add(new File(url.toURI()).getAbsolutePath());
                } catch (URISyntaxException ignored) {
                    entries.add(url.getPath());
                }
            }
            if (!entries.isEmpty()) {
                System.setProperty("java.class.path", entries.stream().collect(Collectors.joining(File.pathSeparator)));
            }
        }
    }
}
