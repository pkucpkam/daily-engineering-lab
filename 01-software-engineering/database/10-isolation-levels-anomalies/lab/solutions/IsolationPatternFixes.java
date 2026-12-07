/**
 * Summarizes which pattern prevents Lost Update across PostgreSQL isolation levels.
 * Run standalone: java IsolationPatternFixes.java
 */
public class IsolationPatternFixes {

    public static String evaluateSafety(String isolation, String updatePattern) {
        return switch (updatePattern) {
            case "APP_READ_MODIFY_WRITE" -> switch (isolation) {
                case "READ_COMMITTED" -> "UNSAFE (Lost Update happens silently!)";
                case "REPEATABLE_READ", "SERIALIZABLE" -> "SAFE with RETRY (throws SQLSTATE 40001 -> must retry!)";
                default -> "UNKNOWN";
            };
            case "ATOMIC_SQL_SET_COL_PLUS_X", "SELECT_FOR_UPDATE", "OPTIMISTIC_VERSION_CHECK" ->
                    "SAFE under READ_COMMITTED (wait + EPQ or 0 rows affected)";
            default -> "UNKNOWN";
        };
    }

    public static void main(String[] args) {
        System.out.println("RMW @ READ_COMMITTED   -> " + evaluateSafety("READ_COMMITTED", "APP_READ_MODIFY_WRITE"));
        System.out.println("RMW @ REPEATABLE_READ  -> " + evaluateSafety("REPEATABLE_READ", "APP_READ_MODIFY_WRITE"));
        System.out.println("Atomic SQL @ RC        -> " + evaluateSafety("READ_COMMITTED", "ATOMIC_SQL_SET_COL_PLUS_X"));
        System.out.println("SELECT FOR UPDATE @ RC -> " + evaluateSafety("READ_COMMITTED", "SELECT_FOR_UPDATE"));
        System.out.println("Optimistic WHERE ver   -> " + evaluateSafety("READ_COMMITTED", "OPTIMISTIC_VERSION_CHECK"));
    }
}
