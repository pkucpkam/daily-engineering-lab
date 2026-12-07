package lab.dsa.trees;

/**
 * Mô phỏng toán học chiều cao cây B+Tree trên trang đĩa (page) PostgreSQL 8 KB
 * so với Red-Black Tree (BST cân bằng) theo số dòng của bảng.
 */
public final class TreeDepthModel {

    public record PageCapacityEstimate(
            int pageSizeBytes,
            int usablePageBytes,
            int entrySizeBytes,
            double fillFactor,
            int effectiveFanOut,
            int bPlusTreeHeight,
            int redBlackBestHeight,
            int redBlackWorstHeight) {
    }

    private TreeDepthModel() {
    }

    /**
     * Ước lượng fan-out và số tầng B+tree cho {@code rowCount} dòng.
     *
     * <p>PostgreSQL dùng page 8192 bytes (trừ ~24B PageHeaderData và ~16B special space = ~8152B khả dụng).
     * Mỗi entry internal cho khóa BIGINT (8B) + ItemId (4B) + IndexTuple header/ctid (8B) + padding ~ 24 bytes.
     * Sau nhiều lần page split ngẫu nhiên, độ đầy trung bình (fill factor) của B+tree thường ~67%-70%.
     */
    public static PageCapacityEstimate estimatePostgresBigintIndex(long rowCount, double fillFactor) {
        int pageSize = 8192;
        int usableBytes = pageSize - 40;
        int entryBytes = 24;
        int maxFanOut = usableBytes / entryBytes;
        int effectiveFanOut = Math.max(2, (int) Math.floor(maxFanOut * fillFactor));

        int height = 1;
        long capacity = effectiveFanOut;
        while (capacity < rowCount) {
            height++;
            capacity = multiplySat(capacity, effectiveFanOut);
        }

        int rbBest = (int) Math.ceil(Math.log(rowCount + 1) / Math.log(2));
        int rbWorst = 2 * rbBest;
        return new PageCapacityEstimate(
                pageSize, usableBytes, entryBytes, fillFactor,
                effectiveFanOut, height, rbBest, rbWorst
        );
    }

    private static long multiplySat(long a, long b) {
        if (a > Long.MAX_VALUE / b) {
            return Long.MAX_VALUE;
        }
        return a * b;
    }
}

