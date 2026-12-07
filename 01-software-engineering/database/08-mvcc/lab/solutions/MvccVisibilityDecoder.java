/**
 * Pure reference evaluator of PostgreSQL tuple visibility rules given a snapshot (xmin, xmax, xip)
 * and a tuple's (t_xmin, t_xmax) transaction status.
 * Run standalone: java MvccVisibilityDecoder.java
 */
public class MvccVisibilityDecoder {

    public static boolean isVisible(long snapXmin, long snapXmax, long activeXidInSnap,
                                    long tupleXmin, boolean xminCommitted,
                                    long tupleXmax, boolean xmaxCommitted) {
        boolean creatorVisible = xminCommitted
                && tupleXmin < snapXmax
                && tupleXmin != activeXidInSnap;
        if (!creatorVisible) {
            return false;
        }
        if (tupleXmax == 0) {
            return true;
        }
        boolean deleterCommittedBeforeSnap = xmaxCommitted
                && tupleXmax < snapXmax
                && tupleXmax != activeXidInSnap;
        return !deleterCommittedBeforeSnap;
    }

    public static void main(String[] args) {
        System.out.println("Old tuple (xmin=100, xmax=105 uncommitted) -> visible="
                + isVisible(102, 106, 105, 100, true, 105, false));
        System.out.println("New tuple (xmin=105 uncommitted)          -> visible="
                + isVisible(102, 106, 105, 105, false, 0, false));
        System.out.println("Old tuple after tx 105 committed (new snap)-> visible="
                + isVisible(106, 107, -1, 100, true, 105, true));
    }
}
