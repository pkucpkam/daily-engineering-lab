package com.lab.conc;

import java.io.File;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Runner executing CHM vs synchronizedMap benchmarks, null rejection checks,
 * same-thread recursive computeIfAbsent reproduction, and forked cross-thread deadlock probe.
 */
public final class ChmLabRunner {

    private ChmLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && "--probe-cyclic-deadlock".equals(args[0])) {
            System.out.println(ChmBenchmarkAndPitfalls.runCrossThreadDeadlockProbeInThisProcess());
            System.exit(0);
            return;
        }

        int cpus = Runtime.getRuntime().availableProcessors();
        System.out.println("=== CONC-06: ConcurrentHashMap Internals Lab ===");
        System.out.printf("CPU cores: %d | Java: %s%n%n", cpus, System.getProperty("java.version"));

        System.out.println("[1] Throughput: ConcurrentHashMap vs Collections.synchronizedMap (12 threads x 250,000 ops):");
        for (ChmBenchmarkAndPitfalls.MapBenchmarkResult r :
                ChmBenchmarkAndPitfalls.compareChmVsSynchronizedMap(12, 250_000)) {
            System.out.printf("  %-22s | %-19s | %,10d ops | %4d ms%n",
                    r.scenario(), r.mapType(), r.totalOps(), r.elapsedMs());
        }
        System.out.println();

        System.out.println("[2] Same-thread Recursive computeIfAbsent trap (hash(\"Aa\") vs hash(\"BB\")):");
        ChmBenchmarkAndPitfalls.RecursiveUpdateOutcome rec =
                ChmBenchmarkAndPitfalls.reproduceSameThreadRecursiveComputeIfAbsent();
        System.out.printf("  hash(\"Aa\")=%d, hash(\"BB\")=%d -> %s: %s%n%n",
                rec.hashAa(), rec.hashBb(), rec.exceptionClass(), rec.exceptionMessage());

        System.out.println("[3] Cross-thread Cyclic computeIfAbsent (\"KEY-ALPHA\" <-> \"KEY-BETA\") in forked JVM:");
        String probeOut = runForkedDeadlockProbe();
        System.out.println("  " + probeOut + "\n");

        System.out.println("[4] Null semantics & mappingCount():");
        ConcurrentHashMap<String, String> chm = new ConcurrentHashMap<>();
        chm.put("ok", "v1");
        String nullKeyEx = catchNpe(() -> chm.put(null, "v"));
        String nullValEx = catchNpe(() -> chm.put("k", null));
        System.out.printf("  put(null, v)->%s | put(k, null)->%s | size=%d | mappingCount=%d%n",
                nullKeyEx, nullValEx, chm.size(), chm.mappingCount());
    }

    private static String catchNpe(Runnable action) {
        try {
            action.run();
            return "ALLOWED";
        } catch (NullPointerException ex) {
            return "NullPointerException";
        }
    }

    private static String runForkedDeadlockProbe() throws Exception {
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String cp = resolveClasspath();
        Process p = new ProcessBuilder(javaBin, "-cp", cp, ChmLabRunner.class.getName(), "--probe-cyclic-deadlock")
                .redirectErrorStream(true)
                .start();
        String out = new String(p.getInputStream().readAllBytes()).trim();
        p.waitFor();
        return out;
    }

    private static String resolveClasspath() {
        ClassLoader cl = ChmLabRunner.class.getClassLoader();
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
