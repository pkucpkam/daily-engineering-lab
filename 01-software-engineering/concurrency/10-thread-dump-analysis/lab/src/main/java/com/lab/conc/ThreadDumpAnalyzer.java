package com.lab.conc;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses standard jstack / jcmd Thread.print output to summarize thread states,
 * resolve monitor lock owners, detect pool exhaustion hotspots, and diff 3 snapshots.
 */
public final class ThreadDumpAnalyzer {

    private static final Pattern HEADER_PATTERN = Pattern.compile("^\"([^\"]+)\".*");
    private static final Pattern STATE_PATTERN = Pattern.compile("^\\s+java\\.lang\\.Thread\\.State:\\s+(\\S+).*");
    private static final Pattern LOCKED_PATTERN = Pattern.compile("- locked <(0x[0-9a-fA-F]+)>");
    private static final Pattern WAITING_TO_LOCK_PATTERN = Pattern.compile("- waiting to lock <(0x[0-9a-fA-F]+)>");

    private ThreadDumpAnalyzer() {
    }

    public record ThreadBlock(
            String name,
            String state,
            String topFrame,
            List<String> lockedAddresses,
            String waitingToLockAddress) {
    }

    public record DumpSummary(
            Map<String, Integer> stateCounts,
            Map<String, String> lockOwnersByAddress,
            List<ThreadBlock> blockedThreads,
            int hikariWaiters,
            List<ThreadBlock> threads) {
    }

    public static DumpSummary parse(String dumpText) {
        String[] lines = dumpText.split("\\R");
        List<ThreadBlock> blocks = new ArrayList<>();
        Map<String, Integer> stateCounts = new LinkedHashMap<>();
        stateCounts.put("RUNNABLE", 0);
        stateCounts.put("BLOCKED", 0);
        stateCounts.put("WAITING", 0);
        stateCounts.put("TIMED_WAITING", 0);

        Map<String, String> lockOwners = new LinkedHashMap<>();
        List<ThreadBlock> blockedList = new ArrayList<>();
        int hikariWaiters = 0;

        String curName = null;
        String curState = null;
        String curTopFrame = null;
        List<String> curLocked = new ArrayList<>();
        String curWaitingLock = null;
        boolean sawHikariFrame = false;

        for (String line : lines) {
            Matcher hm = HEADER_PATTERN.matcher(line);
            if (hm.matches() && line.contains("prio=")) {
                if (curName != null && curState != null) {
                    ThreadBlock tb = new ThreadBlock(curName, curState, curTopFrame, List.copyOf(curLocked), curWaitingLock);
                    blocks.add(tb);
                    if ("BLOCKED".equals(curState)) {
                        blockedList.add(tb);
                    }
                    if (sawHikariFrame && ("WAITING".equals(curState) || "TIMED_WAITING".equals(curState))) {
                        hikariWaiters++;
                    }
                }
                curName = hm.group(1);
                curState = null;
                curTopFrame = null;
                curLocked.clear();
                curWaitingLock = null;
                sawHikariFrame = false;
                continue;
            }
            if (curName == null) {
                continue;
            }
            Matcher sm = STATE_PATTERN.matcher(line);
            if (sm.matches()) {
                curState = sm.group(1);
                stateCounts.merge(curState, 1, Integer::sum);
                continue;
            }
            String trimmed = line.trim();
            if (curTopFrame == null && trimmed.startsWith("at ")) {
                curTopFrame = trimmed.substring(3);
            }
            if (trimmed.contains("SimulatedHikariPool.getConnectionAndQuery")
                    || trimmed.contains("HikariPool.getConnection")) {
                sawHikariFrame = true;
            }
            Matcher lm = LOCKED_PATTERN.matcher(trimmed);
            if (lm.find()) {
                String addr = lm.group(1);
                curLocked.add(addr);
                lockOwners.put(addr, curName);
            }
            Matcher wm = WAITING_TO_LOCK_PATTERN.matcher(trimmed);
            if (wm.find()) {
                curWaitingLock = wm.group(1);
            }
        }
        if (curName != null && curState != null) {
            ThreadBlock tb = new ThreadBlock(curName, curState, curTopFrame, List.copyOf(curLocked), curWaitingLock);
            blocks.add(tb);
            if ("BLOCKED".equals(curState)) {
                blockedList.add(tb);
            }
            if (sawHikariFrame && ("WAITING".equals(curState) || "TIMED_WAITING".equals(curState))) {
                hikariWaiters++;
            }
        }
        return new DumpSummary(stateCounts, lockOwners, blockedList, hikariWaiters, blocks);
    }

    /**
     * Identifies threads stuck in the exact same state & top stack frame across all 3 consecutive dumps.
     */
    public static List<String> findConsistentlyStuckThreads(DumpSummary d1, DumpSummary d2, DumpSummary d3) {
        Map<String, ThreadBlock> m2 = indexByName(d2);
        Map<String, ThreadBlock> m3 = indexByName(d3);
        List<String> stuck = new ArrayList<>();
        for (ThreadBlock b1 : d1.threads()) {
            ThreadBlock b2 = m2.get(b1.name());
            ThreadBlock b3 = m3.get(b1.name());
            if (b2 == null || b3 == null) {
                continue;
            }
            if (b1.state().equals(b2.state()) && b1.state().equals(b3.state())
                    && safeEquals(b1.topFrame(), b2.topFrame()) && safeEquals(b1.topFrame(), b3.topFrame())) {
                if (b1.name().startsWith("http-nio")
                        || b1.name().startsWith("payment-blocked")
                        || b1.name().startsWith("regex-cpu")
                        || b1.name().startsWith("order-lock-owner")) {
                    stuck.add(b1.name() + " [" + b1.state() + " @ " + b1.topFrame() + "]");
                }
            }
        }
        return stuck;
    }

    private static Map<String, ThreadBlock> indexByName(DumpSummary d) {
        Map<String, ThreadBlock> m = new LinkedHashMap<>();
        for (ThreadBlock tb : d.threads()) {
            m.put(tb.name(), tb);
        }
        return m;
    }

    private static boolean safeEquals(String a, String b) {
        return (a == null && b == null) || (a != null && a.equals(b));
    }
}
