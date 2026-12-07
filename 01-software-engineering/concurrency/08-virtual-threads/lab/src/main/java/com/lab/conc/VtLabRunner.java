package com.lab.conc;

import java.io.File;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Runner comparing Platform Pool(200) vs Virtual Threads on simulated HTTP IO,
 * proving DB pool(20) & CPU-bound limits, and capturing real -Djdk.tracePinnedThreads output.
 */
public final class VtLabRunner {

    private VtLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && "--probe-pinning".equals(args[0])) {
            VirtualThreadBenchmarks.triggerSynchronizedPinningVsReentrantLock();
            return;
        }

        int cpus = Runtime.getRuntime().availableProcessors();
        System.out.println("=== CONC-08: Virtual Threads vs Platform Threads Lab ===");
        System.out.printf("CPU cores: %d | Java: %s%n%n", cpus, System.getProperty("java.version"));

        // [1] High-concurrency unblocked IO (2,000 requests x 40ms)
        var platformIo = VirtualThreadBenchmarks.runSimulatedIoRequests(
                "Platform Pool(200)", Executors.newFixedThreadPool(200), 2_000, 40, 0);
        var virtualIo = VirtualThreadBenchmarks.runSimulatedIoRequests(
                "Virtual Threads", Executors.newVirtualThreadPerTaskExecutor(), 2_000, 40, 0);

        System.out.println("[1] IO-bound throughput (2,000 concurrent requests x 40ms wait, unbounded downstream):");
        printResult(platformIo);
        printResult(virtualIo);
        System.out.println();

        // [2] 2,000 requests hitting DB Pool=20 bottleneck
        var platformDb = VirtualThreadBenchmarks.runSimulatedIoRequests(
                "Platform(200) + DB(20)", Executors.newFixedThreadPool(200), 1_000, 20, 20);
        var virtualDb = VirtualThreadBenchmarks.runSimulatedIoRequests(
                "VirtualThreads + DB(20)", Executors.newVirtualThreadPerTaskExecutor(), 1_000, 20, 20);

        System.out.println("[2] Bottleneck reality check (1,000 requests x 20ms SQL inside DB Pool=20):");
        printResult(platformDb);
        printResult(virtualDb);
        System.out.println();

        // [3] CPU-bound workload (36 heavy tasks)
        var cpuPlatform = VirtualThreadBenchmarks.runCpuBoundWorkload(
                "Platform Pool(" + cpus + ")", Executors.newFixedThreadPool(cpus), 36, 2_500_000);
        var cpuVirtual = VirtualThreadBenchmarks.runCpuBoundWorkload(
                "Virtual Threads", Executors.newVirtualThreadPerTaskExecutor(), 36, 2_500_000);
        System.out.println("[3] CPU-bound workload (36 heavy loops):");
        printResult(cpuPlatform);
        printResult(cpuVirtual);
        System.out.println();

        // [4] Fork child JVM with -Djdk.tracePinnedThreads=short to capture real JDK 21 pinning output
        System.out.println("[4] Capturing JDK 21 pinning trace (-Djdk.tracePinnedThreads=short):");
        System.out.println(runForkedPinningProbe());
    }

    private static void printResult(VirtualThreadBenchmarks.ThroughputResult r) {
        System.out.printf("  %-26s | %,6d reqs | %4d ms | distinctThreads=%,5d | threadLocals=%,5d%n",
                r.mode(), r.requestCount(), r.elapsedMs(),
                r.distinctThreadCount(), r.threadLocalObjectsCreated());
    }

    private static String runForkedPinningProbe() throws Exception {
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String cp = resolveClasspath();
        Process p = new ProcessBuilder(
                javaBin,
                "-Djdk.tracePinnedThreads=short",
                "-cp", cp,
                VtLabRunner.class.getName(),
                "--probe-pinning")
                .redirectErrorStream(true)
                .start();
        String out = new String(p.getInputStream().readAllBytes()).trim();
        p.waitFor();
        return out;
    }

    private static String resolveClasspath() {
        ClassLoader cl = VtLabRunner.class.getClassLoader();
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
                return entries.stream().collect(Collectors.joining(File.pathSeparator));
            }
        }
        return System.getProperty("java.class.path");
    }
}
