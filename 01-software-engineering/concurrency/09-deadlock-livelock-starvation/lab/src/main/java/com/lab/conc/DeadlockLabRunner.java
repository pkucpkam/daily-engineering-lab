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
import java.util.concurrent.CountDownLatch;
import java.util.stream.Collectors;

/**
 * Runner demonstrating real A <-> B deadlock captured via jstack, lock ordering fix,
 * lockstep livelock vs jitter backoff, and starvation due to unfairness.
 */
public final class DeadlockLabRunner {

    private DeadlockLabRunner() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && "--probe-deadlock".equals(args[0])) {
            AccountTransferAndHazards.triggerInfiniteDeadlockForDumpProbe();
            return;
        }

        System.out.println("=== CONC-09: Deadlock, Livelock & Starvation Lab ===");
        System.out.printf("CPU cores: %d | Java: %s%n%n",
                Runtime.getRuntime().availableProcessors(),
                System.getProperty("java.version"));

        // [1] Real A <-> B Deadlock + jstack capture from isolated child JVM
        System.out.println("[1] Real A <-> B Transfer Deadlock captured via jstack:");
        captureDeadlockJstackExcerpt();
        System.out.println();

        // [2] Fixed with Canonical Lock Ordering
        AccountTransferAndHazards.Account accA = new AccountTransferAndHazards.Account(101, 100_000);
        AccountTransferAndHazards.Account accB = new AccountTransferAndHazards.Account(202, 100_000);
        CountDownLatch done = new CountDownLatch(4);
        long startOrder = System.nanoTime();
        for (int t = 0; t < 4; t++) {
            final boolean forward = (t % 2 == 0);
            new Thread(() -> {
                for (int i = 0; i < 5_000; i++) {
                    if (forward) {
                        AccountTransferAndHazards.transferSafeLockOrdering(accA, accB, 1);
                    } else {
                        AccountTransferAndHazards.transferSafeLockOrdering(accB, accA, 1);
                    }
                }
                done.countDown();
            }).start();
        }
        done.await();
        long orderMs = (System.nanoTime() - startOrder) / 1_000_000L;
        System.out.printf("[2] Lock Ordering Fix (20,000 mutual A<->B transfers in %d ms): A=%d, B=%d, Sum=%d (expected 200000)%n%n",
                orderMs, accA.balance(), accB.balance(), accA.balance() + accB.balance());

        // [3] Livelock vs Jitter Backoff
        AccountTransferAndHazards.LivelockOutcome livelock =
                AccountTransferAndHazards.simulateLockstepLivelock(250);
        System.out.printf("[3a] Naive Lockstep tryLock() Livelock (250 rounds): completed=%d, failedCollisions=%d, jmxDeadlocked=%s%n",
                livelock.completedTransfers(), livelock.failedCollisions(),
                livelock.deadlockedThreadIds() == null ? "null (threads active!)" : livelock.deadlockedThreadIds().length);

        boolean ok1 = AccountTransferAndHazards.transferWithTryLockJitter(accA, accB, 50, 200);
        System.out.printf("[3b] tryLock + Random Jitter Backoff: transferSucceeded=%s%n%n", ok1);

        // [4] Starvation check
        AccountTransferAndHazards.StarvationOutcome starvation =
                AccountTransferAndHazards.compareFairnessStarvation(120);
        System.out.printf("[4] Waiter Lock Acquisitions in 120ms under greedy contender: nonFair=%d | fair(FIFO)=%d%n",
                starvation.nonFairWaiterAcquisitions(), starvation.fairWaiterAcquisitions());
    }

    private static void captureDeadlockJstackExcerpt() throws Exception {
        String javaBin = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String jstackBin = Path.of(System.getProperty("java.home"), "bin", "jstack").toString();
        Process child = new ProcessBuilder(
                javaBin, "-cp", resolveClasspath(), DeadlockLabRunner.class.getName(), "--probe-deadlock")
                .redirectErrorStream(true)
                .start();

        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(child.getInputStream()));
            String line;
            long childPid = -1;
            while ((line = reader.readLine()) != null) {
                if (line.startsWith("CHILD_READY_PID=")) {
                    childPid = Long.parseLong(line.substring("CHILD_READY_PID=".length()).trim());
                    break;
                }
            }
            if (childPid > 0) {
                Process jstack = new ProcessBuilder(jstackBin, Long.toString(childPid))
                        .redirectErrorStream(true)
                        .start();
                String dump = new String(jstack.getInputStream().readAllBytes());
                jstack.waitFor();
                int idx = dump.indexOf("Found one Java-level deadlock");
                if (idx >= 0) {
                    System.out.println(dump.substring(idx).trim());
                } else {
                    System.out.println("  (jstack completed; excerpt length=" + dump.length() + ")");
                }
            }
        } finally {
            child.destroyForcibly();
            child.waitFor();
        }
    }

    private static String resolveClasspath() {
        ClassLoader cl = DeadlockLabRunner.class.getClassLoader();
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
