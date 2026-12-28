package lab.architecture.ddd;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lab.architecture.ddd.app.VersionedStore;
import lab.architecture.ddd.app.VersionedStore.Versioned;
import lab.architecture.ddd.domain.Sku;
import lab.architecture.ddd.domain.StockItem;
import org.junit.jupiter.api.Test;

/** 20 người mua 20 mã KHÁC NHAU, đọc cùng lúc rồi mới ghi. Chạy tuần tự nên kết quả luôn giống nhau. */
class AggregateSizeTest {
    private static final int BUYERS = 20;

    private static Map<Sku, StockItem> warehouse() {
        Map<Sku, StockItem> items = new HashMap<>();
        for (int i = 0; i < BUYERS; i++) items.put(new Sku("S" + i), new StockItem(new Sku("S" + i), 10));
        return items;
    }

    private static Map<Sku, StockItem> deepCopy(Map<Sku, StockItem> source) {
        Map<Sku, StockItem> copy = new HashMap<>();
        source.forEach((sku, item) -> copy.put(sku, item.copy()));
        return copy;
    }

    @Test
    void wholeWarehouseAsOneAggregateConflicts() {
        VersionedStore<String, Map<Sku, StockItem>> store = new VersionedStore<>(AggregateSizeTest::deepCopy);
        store.insert("HN", warehouse());
        List<Versioned<Map<Sku, StockItem>>> loaded = new ArrayList<>();
        for (int i = 0; i < BUYERS; i++) loaded.add(store.load("HN"));
        int success = 0;
        for (int i = 0; i < BUYERS; i++) {
            loaded.get(i).value().get(new Sku("S" + i)).reserve(1);
            if (store.save("HN", loaded.get(i))) success++;
        }
        System.out.println("Aggregate = cả kho: " + success + "/" + BUYERS + " thành công");
        assertThat(success).isEqualTo(1);
    }

    @Test
    void oneAggregatePerSkuDoesNot() {
        VersionedStore<Sku, StockItem> store = new VersionedStore<>(StockItem::copy);
        warehouse().forEach(store::insert);
        List<Versioned<StockItem>> loaded = new ArrayList<>();
        for (int i = 0; i < BUYERS; i++) loaded.add(store.load(new Sku("S" + i)));
        int success = 0;
        for (Versioned<StockItem> item : loaded) {
            item.value().reserve(1);
            if (store.save(item.value().sku(), item)) success++;
        }
        System.out.println("Aggregate = một mã hàng: " + success + "/" + BUYERS + " thành công");
        assertThat(success).isEqualTo(BUYERS);
    }
}
