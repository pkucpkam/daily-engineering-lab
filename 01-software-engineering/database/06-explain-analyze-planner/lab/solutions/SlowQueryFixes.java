/**
 * Quick diagnostic decision helper summarizing PostgreSQL join choices and slow-query patterns.
 * Run standalone: java SlowQueryFixes.java
 */
public class SlowQueryFixes {

    public static String chooseJoinAlgorithm(long outerRows, boolean innerHasIndexOnJoinKey, boolean bothAlreadySorted) {
        if (outerRows <= 200 && innerHasIndexOnJoinKey) {
            return "Nested Loop + Inner Index Scan (fast first-row / LIMIT latency)";
        }
        if (bothAlreadySorted) {
            return "Merge Join (sequential stream merge, O(N + M) without large hash table)";
        }
        return "Hash Join (build smaller input into work_mem hash table, O(N + M))";
    }

    public static void main(String[] args) {
        System.out.println("15 rows + PK index      -> " + chooseJoinAlgorithm(15, true, false));
        System.out.println("50,000 rows unsorted    -> " + chooseJoinAlgorithm(50_000, true, false));
        System.out.println("50,000 rows pre-sorted  -> " + chooseJoinAlgorithm(50_000, false, true));
    }
}
