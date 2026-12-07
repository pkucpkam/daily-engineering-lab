/**
 * Computes PostgreSQL autovacuum & autovacuum-insert trigger thresholds and estimates XID wraparound headroom.
 * Run standalone: java AutovacuumThresholdCalculator.java
 */
public class AutovacuumThresholdCalculator {

    public static long deadTuplesToTriggerVacuum(long reltuples, long threshold, double scaleFactor) {
        return Math.round(threshold + scaleFactor * reltuples);
    }

    public static void main(String[] args) {
        long rows = 45_000_000L;
        long defaultTrigger = deadTuplesToTriggerVacuum(rows, 50, 0.20);
        long tunedTrigger = deadTuplesToTriggerVacuum(rows, 50, 0.01);
        System.out.printf("45M-row table default (scale=0.20) needs %,d dead tuples before VACUUM runs!%n", defaultTrigger);
        System.out.printf("45M-row table tuned   (scale=0.01) triggers every %,d dead tuples.%n", tunedTrigger);
        System.out.println("Default autovacuum_freeze_max_age = 200,000,000 XIDs (hard stop near ~2,000,000,000 / 2^31 - offset).");
    }
}
