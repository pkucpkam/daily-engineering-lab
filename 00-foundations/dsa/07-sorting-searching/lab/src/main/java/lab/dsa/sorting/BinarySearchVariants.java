package lab.dsa.sorting;

/**
 * Các biến thể Binary Search thực dụng (an toàn tràn số mid = (lo + hi) >>> 1):
 * 1) lowerBound: chỉ số đầu tiên có a[idx] >= target (dùng cho range query, B-tree node lookup)
 * 2) upperBound: chỉ số đầu tiên có a[idx] > target (đếm số lượng phần tử == target: upper - lower)
 * 3) Binary Search on Answer: tìm công suất/tốc độ tối thiểu thỏa mãn ràng buộc SLA/deadline.
 */
public final class BinarySearchVariants {

    private BinarySearchVariants() {
    }

    public static int lowerBound(int[] sorted, int target) {
        int lo = 0;
        int hi = sorted.length; // Nửa khoảng [lo, hi)
        while (lo < hi) {
            int mid = (lo + hi) >>> 1; // Không bao giờ tràn số khi lo + hi > Integer.MAX_VALUE!
            if (sorted[mid] < target) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    public static int upperBound(int[] sorted, int target) {
        int lo = 0;
        int hi = sorted.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (sorted[mid] <= target) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    public static int countOccurrences(int[] sorted, int target) {
        return upperBound(sorted, target) - lowerBound(sorted, target);
    }

    /**
     * Binary Search on Answer: Có các batch jobs kích thước weights[i] cần chạy tuần tự
     * theo thứ tự hàng đợi trong tối đa maxBatches (ví dụ maxDays ngày).
     * Tìm dung lượng tối thiểu mỗi batch để kịp deadline.
     */
    public static int minBatchCapacityForDeadline(int[] jobWeights, int maxBatches) {
        int lo = 0;
        int hi = 0;
        for (int w : jobWeights) {
            lo = Math.max(lo, w); // Tối thiểu phải gánh được job nặng nhất
            hi += w;              // Tối đa gom tất cả vào 1 batch duy nhất
        }

        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (canFinishWithinBatches(jobWeights, maxBatches, mid)) {
                hi = mid; // Thỏa mãn -> thử ép công suất nhỏ hơn nữa
            } else {
                lo = mid + 1; // Không kịp -> bắt buộc tăng công suất
            }
        }
        return lo;
    }

    private static boolean canFinishWithinBatches(int[] weights, int maxBatches, int capacity) {
        int batchesUsed = 1;
        int currentLoad = 0;
        for (int w : weights) {
            if (currentLoad + w > capacity) {
                batchesUsed++;
                currentLoad = 0;
            }
            currentLoad += w;
            if (batchesUsed > maxBatches) {
                return false;
            }
        }
        return true;
    }
}

