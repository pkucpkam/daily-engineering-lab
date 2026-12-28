package lab.architecture.ddd.app;

import java.util.HashMap;
import java.util.Map;
import java.util.function.UnaryOperator;

/** Bảng có cột version thu nhỏ: ghi thành công chỉ khi version chưa đổi từ lúc đọc (optimistic lock). */
public final class VersionedStore<K, V> {
    public record Versioned<V>(V value, long version) { }

    private final Map<K, Versioned<V>> rows = new HashMap<>();
    private final UnaryOperator<V> copier; // DB trả bản sao, không trả object đang dùng chung

    public VersionedStore(UnaryOperator<V> copier) { this.copier = copier; }

    public synchronized void insert(K id, V value) { rows.put(id, new Versioned<>(copier.apply(value), 0)); }

    public synchronized Versioned<V> load(K id) {
        Versioned<V> row = rows.get(id);
        return new Versioned<>(copier.apply(row.value()), row.version());
    }

    public synchronized boolean save(K id, Versioned<V> changed) {
        if (rows.get(id).version() != changed.version()) return false;
        rows.put(id, new Versioned<>(copier.apply(changed.value()), changed.version() + 1));
        return true;
    }
}
