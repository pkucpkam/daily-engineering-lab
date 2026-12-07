/**
 * Reference index type selector mapping PostgreSQL query patterns to the optimal index type.
 * Run standalone: java IndexSelectorMatrix.java
 */
public class IndexSelectorMatrix {

    public static String recommendIndex(String queryPattern) {
        return switch (queryPattern) {
            case "LIKE '%abc%'" -> "GIN (column gin_trgm_ops) with pg_trgm extension";
            case "FULL_TEXT_SEARCH" -> "GIN (to_tsvector(...) stored column)";
            case "TIME_SERIES_APPEND_ONLY_1B_ROWS" -> "BRIN (created_at) WITH (pages_per_range = 32..128)";
            case "CASE_INSENSITIVE_LOGIN" -> "Expression B-tree Index on (lower(email))";
            case "ONLY_1_PERCENT_PENDING_ROWS" -> "Partial B-tree Index WHERE status = 'PENDING'";
            case "GEO_RANGE_OVERLAP" -> "GiST (geom / tstzrange)";
            default -> "Standard B-tree";
        };
    }

    public static void main(String[] args) {
        for (String p : new String[]{
                "LIKE '%abc%'", "FULL_TEXT_SEARCH", "TIME_SERIES_APPEND_ONLY_1B_ROWS",
                "CASE_INSENSITIVE_LOGIN", "ONLY_1_PERCENT_PENDING_ROWS", "GEO_RANGE_OVERLAP"}) {
            System.out.printf("%-34s -> %s%n", p, recommendIndex(p));
        }
    }
}
