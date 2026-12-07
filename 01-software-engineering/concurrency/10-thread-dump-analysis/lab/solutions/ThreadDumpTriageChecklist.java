import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reference standalone thread-dump triage tool (also applicable to Java 7 jstack / kill -3 dumps).
 * Summarizes thread states and resolves monitor lock owners for BLOCKED threads.
 *
 * Run standalone: java ThreadDumpTriageChecklist.java
 */
public class ThreadDumpTriageChecklist {

    public static void main(String[] args) {
        String sample = """
                "ajp-executor-threads-45" #91 prio=5 os_prio=0 tid=0x01 nid=0x5b waiting on condition
                   java.lang.Thread.State: WAITING (parking)
                    at sun.misc.Unsafe.park(Native Method)
                    - parking to wait for  <0x00000006c010a000> (a java.util.concurrent.locks.AbstractQueuedSynchronizer$ConditionObject)
                    at org.jboss.jca.core.connectionmanager.pool.semaphore.Semaphore.tryAcquire(Semaphore.java:78)

                "batch-job-1" #12 prio=5 os_prio=0 tid=0x02 nid=0x0c runnable
                   java.lang.Thread.State: RUNNABLE
                    at java.net.SocketInputStream.socketRead0(Native Method)
                    - locked <0x00000006c020b110> (a com.app.BillingCache)

                "http-executor-19" #55 prio=5 os_prio=0 tid=0x03 nid=0x37 waiting for monitor entry
                   java.lang.Thread.State: BLOCKED (on object monitor)
                    at com.app.BillingService.getRate(BillingService.java:88)
                    - waiting to lock <0x00000006c020b110> (a com.app.BillingCache)
                """;

        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, String> ownerMap = new LinkedHashMap<>();
        Map<String, String> blockedOn = new LinkedHashMap<>();

        String cur = null;
        for (String line : sample.split("\\R")) {
            if (line.startsWith("\"")) {
                cur = line.substring(1, line.indexOf('"', 1));
            } else if (cur != null && line.contains("Thread.State:")) {
                String st = line.trim().split("\\s+")[1];
                counts.merge(st, 1, Integer::sum);
            } else if (cur != null) {
                Matcher locked = Pattern.compile("- locked <(0x[0-9a-fA-F]+)>").matcher(line);
                if (locked.find()) {
                    ownerMap.put(locked.group(1), cur);
                }
                Matcher waiting = Pattern.compile("- waiting to lock <(0x[0-9a-fA-F]+)>").matcher(line);
                if (waiting.find()) {
                    blockedOn.put(cur, waiting.group(1));
                }
            }
        }

        System.out.println("Triage state summary: " + counts);
        blockedOn.forEach((waiter, lockAddr) ->
                System.out.println("Blocked culprit: '" + waiter + "' waits on <" + lockAddr
                        + "> owned by '" + ownerMap.getOrDefault(lockAddr, "UNKNOWN") + "'"));
    }
}
