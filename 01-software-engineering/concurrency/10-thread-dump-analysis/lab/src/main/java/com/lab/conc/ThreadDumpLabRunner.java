package com.lab.conc;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Spawns an incident JVM, captures 3 real jcmd <pid> Thread.print snapshots spaced 400ms apart,
 * parses them with ThreadDumpAnalyzer, and diagnoses Hikari pool exhaustion, monitor blockers, and CPU spinner.
 */
public final class ThreadDumpLabRunner {

    private ThreadDumpLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && "--incident".equals(args[0])) {
            StarvationIncidentSimulator.runIncidentUntilDestroyed();
            return;
        }

        System.out.println("=== CONC-10: Thread Dump Analysis Lab (3x jcmd Thread.print) ===");
        System.out.printf("CPU cores: %d | Java: %s%n%n",
                Runtime.getRuntime().availableProcessors(),
                System.getProperty("java.version"));

        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String jcmdBin = Path.of(System.getProperty("java.home"), "bin", "jcmd").toString();

        Process child = new ProcessBuilder(
                javaBin, "-cp", resolveClasspath(), ThreadDumpLabRunner.class.getName(), "--incident")
                .redirectErrorStream(true)
                .start();

        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(child.getInputStream()));
            String line;
            long childPid = -1;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("INCIDENT_READY_PID=")) {
                    childPid = Long.parseLong(line.substring("INCIDENT_READY_PID=".length()).trim());
                    break;
                }
            }
            if (childPid <= 0) {
                throw new IllegalStateException("Failed to start incident child JVM");
            }

            List<String> rawDumps = new ArrayList<>(3);
            List<ThreadDumpAnalyzer.DumpSummary> summaries = new ArrayList<>(3);
            for (int snap = 1; snap <= 3; snap++) {
                String dump = captureJcmdThreadPrint(jcmdBin, childPid);
                rawDumps.add(dump);
                ThreadDumpAnalyzer.DumpSummary summary = ThreadDumpAnalyzer.parse(dump);
                summaries.add(summary);
                System.out.printf("[Dump #%d @ t+%dms] states=%s | blocked=%d | hikariWaiters=%d%n",
                        snap, (snap - 1) * 400,
                        summary.stateCounts(),
                        summary.blockedThreads().size(),
                        summary.hikariWaiters());
                if (snap < 3) {
                    Thread.sleep(400);
                }
            }

            System.out.println("\n[Lock Ownership Trace from Dump #1]:");
            ThreadDumpAnalyzer.DumpSummary s1 = summaries.get(0);
            for (ThreadDumpAnalyzer.ThreadBlock blk : s1.blockedThreads()) {
                String owner = s1.lockOwnersByAddress().getOrDefault(blk.waitingToLockAddress(), "UNKNOWN");
                System.out.printf("  %-22s [BLOCKED] waiting to lock <%s> -> held by '%s'%n",
                        blk.name(), blk.waitingToLockAddress(), owner);
            }

            System.out.println("\n[Cross-3-Dump Correlation (unchanged frame across all 3 snapshots = stuck/spinning)]:");
            List<String> stuck = ThreadDumpAnalyzer.findConsistentlyStuckThreads(
                    summaries.get(0), summaries.get(1), summaries.get(2));
            System.out.println("  Total stuck/spinning threads identified: " + stuck.size());
            stuck.stream().limit(8).forEach(st -> System.out.println("   -> " + st));

            System.out.println("\n[Excerpt of Raw jcmd Thread.print Output (http-nio & payment-blocked)]:");
            printRelevantExcerpt(rawDumps.get(0));
        } finally {
            child.destroyForcibly();
            child.waitFor();
        }
    }

    private static String captureJcmdThreadPrint(String jcmdBin, long pid) throws Exception {
        Process p = new ProcessBuilder(jcmdBin, Long.toString(pid), "Thread.print")
                .redirectErrorStream(true)
                .start();
        String output = new String(p.getInputStream().readAllBytes());
        p.waitFor();
        return output;
    }

    private static void printRelevantExcerpt(String dump) {
        String[] lines = dump.split("\\R");
        boolean printing = false;
        int printedLines = 0;
        for (String line : lines) {
            if (line.startsWith("\"http-nio-8080-exec-1\"")
                    || line.startsWith("\"order-lock-owner\"")
                    || line.startsWith("\"payment-blocked-1\"")
                    || line.startsWith("\"regex-cpu-spinner\"")) {
                printing = true;
            } else if (line.isBlank()) {
                printing = false;
            }
            if (printing && printedLines < 28) {
                System.out.println("  " + line);
                printedLines++;
            }
        }
    }

    private static String resolveClasspath() {
        ClassLoader cl = ThreadDumpLabRunner.class.getClassLoader();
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
