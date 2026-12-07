/**
 * Reference composite index column ordering guide (Equality -> Sort/Range -> INCLUDE payload).
 * Run standalone: java CompositeIndexBuilderGuide.java
 */
public class CompositeIndexBuilderGuide {

    public static String designOptimalIndex(
            String table, String equalityCols, String rangeOrSortCol, String includeCols) {
        String keyPart = (rangeOrSortCol == null || rangeOrSortCol.isBlank())
                ? equalityCols
                : equalityCols + ", " + rangeOrSortCol;
        String incPart = (includeCols == null || includeCols.isBlank())
                ? ""
                : " INCLUDE (" + includeCols + ")";
        return "CREATE INDEX CONCURRENTLY idx_" + table + "_opt ON " + table + " (" + keyPart + ")" + incPart + ";";
    }

    public static void main(String[] args) {
        System.out.println(designOptimalIndex(
                "merchant_orders", "merchant_id, status", "created_at DESC", "id, total_cents"));
    }
}
