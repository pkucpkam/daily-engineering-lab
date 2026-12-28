package lab.architecture.ddd.domain;

/** Aggregate nhỏ: một mã hàng, một bất biến (không bán quá số tồn). */
public class StockItem {
    private final Sku sku;
    private int available;

    public StockItem(Sku sku, int available) {
        this.sku = sku;
        this.available = available;
    }

    public void reserve(int quantity) {
        if (quantity > available) throw new IllegalStateException("hết hàng " + sku.value());
        available -= quantity;
    }

    public Sku sku() { return sku; }
    public int available() { return available; }
    public StockItem copy() { return new StockItem(sku, available); }
}
