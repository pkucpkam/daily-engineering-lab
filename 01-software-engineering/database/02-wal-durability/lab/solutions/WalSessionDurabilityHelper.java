/**
 * Reference decision matrix & JDBC session-level durability setting for telemetry vs financial commits.
 * Run standalone: java WalSessionDurabilityHelper.java
 */
public class WalSessionDurabilityHelper {

    public static String chooseSyncCommitSql(String workloadType) {
        return switch (workloadType) {
            case "PAYMENT_LEDGER", "ORDER_CREATE" -> "SET LOCAL synchronous_commit = 'on'";
            case "AUDIT_CLICKSTREAM", "METRIC_HEARTBEAT" -> "SET LOCAL synchronous_commit = 'off'";
            default -> "SET LOCAL synchronous_commit = 'on'";
        };
    }

    public static void main(String[] args) {
        System.out.println("Financial ledger SQL -> " + chooseSyncCommitSql("PAYMENT_LEDGER"));
        System.out.println("Non-critical audit SQL -> " + chooseSyncCommitSql("AUDIT_CLICKSTREAM"));
    }
}
