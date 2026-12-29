package lab.distributed.search;

import java.util.ArrayList;
import java.util.List;

/** Đưa sự kiện sản phẩm vào index. Khi đang dựng lại, mỗi sự kiện đi vào cả index cũ và mới. */
public final class ProductIndexer {
    public record ProductChanged(long id, String name, long version, boolean deleted) {}

    private final SearchCluster cluster;
    private final List<String> targets = new ArrayList<>();

    public ProductIndexer(SearchCluster cluster, String index) {
        this.cluster = cluster;
        targets.add(index);
    }

    public void alsoWriteTo(String index) {
        targets.add(index);
    }

    public void stopWritingTo(String index) {
        targets.remove(index);
    }

    public void handle(ProductChanged event) {
        targets.forEach(index -> apply(index, event));
    }

    /** Chép ảnh chụp từ DB. Dòng nào đã có sự kiện mới hơn thì ảnh chụp tự thua. */
    public void backfill(String index, List<ProductChanged> snapshot) {
        snapshot.forEach(row -> apply(index, row));
    }

    private void apply(String index, ProductChanged event) {
        if (event.deleted()) {
            cluster.delete(index, event.id(), event.version());
        } else {
            cluster.put(index, event.id(), event.name(), event.version());
        }
    }
}
