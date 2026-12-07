package lab.concurrency.jmm.solutions;

import java.util.Collections;
import java.util.Map;

/**
 * Lời giải tham khảo E7/E8: Safe Publication 1 đối tượng cấu hình bất biến giữa các thread
 * trên Java 7 / Java 21 bằng 4 cơ chế chuẩn JMM (không cần khóa khi đọc):
 * 1) Static initializer (JVM class initialization lock)
 * 2) volatile reference + immutable snapshot
 * 3) final field guarantee (JLS §17.5)
 * 4) Collections.unmodifiableMap bọc bên trong đối tượng immutable xuất bản an toàn.
 */
public final class SafeConfigSnapshotPublisher {

    public static final class ImmutablePricingTable {
        private final long version;
        private final Map<String, Integer> rates;

        public ImmutablePricingTable(long version, Map<String, Integer> sourceRates) {
            this.version = version;
            // Defensive copy + unmodifiable wrapper đảm bảo không ai sửa được sau constructor
            this.rates = Collections.unmodifiableMap(Map.copyOf(sourceRates));
        }

        public long version() {
            return version;
        }

        public int rateFor(String tier) {
            return rates.getOrDefault(tier, 0);
        }
    }

    // Tham chiếu volatile đảm bảo happens-before từ thread reload sang mọi reader thread
    private volatile ImmutablePricingTable current =
            new ImmutablePricingTable(1L, Map.of("STANDARD", 100, "VIP", 80));

    public void reload(long newVersion, Map<String, Integer> updatedRates) {
        this.current = new ImmutablePricingTable(newVersion, updatedRates);
    }

    public int quote(String tier) {
        return current.rateFor(tier);
    }

    public static void main(String[] args) {
        SafeConfigSnapshotPublisher publisher = new SafeConfigSnapshotPublisher();
        System.out.println("Initial VIP rate: " + publisher.quote("VIP"));
        publisher.reload(2L, Map.of("STANDARD", 110, "VIP", 75));
        System.out.println("Reloaded VIP rate: " + publisher.quote("VIP") + " (version=" + publisher.current.version() + ")");
    }
}
