import java.lang.annotation.*;
import java.lang.reflect.*;
import java.util.*;

/** BẢN ĐÃ SỬA. Mô phỏng tối giản một service Spring: bean được bọc proxy, @Transactional do proxy xử lý. Chạy: java OrderImport.java */
public class OrderImport {

    @Retention(RetentionPolicy.RUNTIME) @interface Transactional {}

    record Line(String orderId, String sku, int quantity) {}

    // ---- "Database": ghi trong transaction thì gom lại, ngoài transaction thì auto-commit ----
    static final class MiniDb {
        final List<String> orders = new ArrayList<>();
        final Map<String, Integer> stock = new TreeMap<>(Map.of("SKU-1", 10, "SKU-2", 1, "SKU-3", 10));
        private List<String> ordersBackup;
        private Map<String, Integer> stockBackup;

        void begin()    { ordersBackup = new ArrayList<>(orders); stockBackup = new TreeMap<>(stock); log("TX  BEGIN"); }
        void commit()   { ordersBackup = null; log("TX  COMMIT"); }
        void rollback() { orders.clear(); orders.addAll(ordersBackup); stock.clear(); stock.putAll(stockBackup); ordersBackup = null; log("TX  ROLLBACK"); }
        private String mode() { return ordersBackup == null ? "[autocommit]" : "[trong transaction]"; }

        void insertOrder(Line line) {
            orders.add(line.orderId());
            log("SQL INSERT INTO orders VALUES ('" + line.orderId() + "') " + mode());
        }
        void decreaseStock(Line line) {
            int left = stock.get(line.sku()) - line.quantity();
            if (left < 0) throw new IllegalStateException("violates check constraint \"stock_non_negative\" sku=" + line.sku());
            stock.put(line.sku(), left);
            log("SQL UPDATE stock SET quantity=" + left + " WHERE sku='" + line.sku() + "' " + mode());
        }
    }

    interface OrderService {
        void saveOrder(Line line);
    }

    static class OrderServiceImpl implements OrderService {
        private final MiniDb db;
        OrderServiceImpl(MiniDb db) { this.db = db; }

        @Transactional
        @Override public void saveOrder(Line line) {
            db.insertOrder(line);
            db.decreaseStock(line);
        }
    }

    /** Bean riêng cho việc điều phối: nhận OrderService đã được bọc proxy, nên mỗi đơn có transaction của mình. */
    static class OrderFileImporter {
        private final OrderService orderService;
        OrderFileImporter(OrderService orderService) { this.orderService = orderService; }

        void importFile(List<Line> lines) {
            for (Line line : lines) {
                try {
                    orderService.saveOrder(line);
                } catch (RuntimeException e) {
                    log("WARN bỏ qua đơn " + line.orderId() + ": " + e.getMessage());
                }
            }
        }
    }

    /** "Container": bọc bean bằng proxy, method nào có @Transactional thì mở transaction quanh nó. */
    static OrderService container(OrderServiceImpl target, MiniDb db) {
        InvocationHandler handler = (proxy, method, args) -> {
            Method implementation = target.getClass().getMethod(method.getName(), method.getParameterTypes());
            boolean transactional = implementation.isAnnotationPresent(Transactional.class);
            if (transactional) db.begin();
            try {
                Object result = method.invoke(target, args);
                if (transactional) db.commit();
                return result;
            } catch (InvocationTargetException e) {
                if (transactional) db.rollback();
                throw e.getCause();
            }
        };
        return (OrderService) Proxy.newProxyInstance(OrderImport.class.getClassLoader(), new Class<?>[]{OrderService.class}, handler);
    }

    static void log(String message) { System.out.println(message); }

    public static void main(String[] args) {
        MiniDb db = new MiniDb();
        OrderService service = container(new OrderServiceImpl(db), db);

        log("== API POST /orders (một đơn, hết hàng)");
        try { service.saveOrder(new Line("WEB-1", "SKU-2", 5)); } catch (RuntimeException e) { log("HTTP 409 " + e.getMessage()); }

        log("== Job nhập file đêm");
        new OrderFileImporter(service).importFile(List.of(new Line("F-1", "SKU-1", 2), new Line("F-2", "SKU-2", 5), new Line("F-3", "SKU-3", 1)));

        log("== Đối soát");
        log("orders = " + db.orders);
        log("stock  = " + db.stock);
    }
}
