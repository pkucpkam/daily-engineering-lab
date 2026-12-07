/**
 * Reference rule-of-thumb evaluator explaining PostgreSQL B-Tree scan choices & Index-Only Scan readiness.
 * Run standalone: java BtreeScanDecisionGuide.java
 */
public class BtreeScanDecisionGuide {

    public static String predictScanPlan(double selectivityFraction, boolean onlyIndexedColumns, boolean vmAllVisible) {
        if (onlyIndexedColumns && selectivityFraction < 0.30) {
            return vmAllVisible
                    ? "Index-Only Scan (Heap Fetches: 0 -> optimal!)"
                    : "Index-Only Scan with Heap Fetches > 0 (needs VACUUM for Visibility Map!)";
        }
        if (selectivityFraction <= 0.01) {
            return "Index Scan (few random page lookups)";
        }
        if (selectivityFraction <= 0.15) {
            return "Bitmap Index Scan + Bitmap Heap Scan (sorted physical page order)";
        }
        return "Seq Scan (cheaper sequential I/O than random index jumps!)";
    }

    public static void main(String[] args) {
        System.out.println("0.02% rows -> " + predictScanPlan(0.0002, false, false));
        System.out.println("4.00% rows -> " + predictScanPlan(0.04, false, false));
        System.out.println("20.0% rows -> " + predictScanPlan(0.20, false, false));
        System.out.println("COUNT(*) pre-VACUUM  -> " + predictScanPlan(0.001, true, false));
        System.out.println("COUNT(*) post-VACUUM -> " + predictScanPlan(0.001, true, true));
    }
}
