package lab.incident.metaspace.fixed;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Bản sửa tham chiếu độc lập (tương thích JBoss AS 7.1.1 / Servlet Filter / Thread Pool):
 * - Luôn bọc try { context.set(...); ... } finally { context.remove(); } trên worker thread!
 * - Trên Servlet/JBoss, bổ sung ServletContextListener.contextDestroyed() để đóng thread pool
 *   và deregister JDBC Driver nếu driver bị đóng gói nhầm trong WAR.
 */
public final class CleanContextFilterFixed {

    private static final ThreadLocal<Object> REQUEST_CONTEXT = new ThreadLocal<>();

    public static void executeRequest(Object deploymentContext, Runnable businessLogic) {
        REQUEST_CONTEXT.set(deploymentContext);
        try {
            businessLogic.run();
        } finally {
            // Bắt buộc xóa sạch khỏi ThreadLocalMap của worker thread trước khi trả thread về pool!
            REQUEST_CONTEXT.remove();
        }
    }

    public static void main(String[] args) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> f = pool.submit(() ->
                    executeRequest("tenant-ctx-v1", () -> {
                        if (REQUEST_CONTEXT.get() == null) {
                            throw new IllegalStateException("Missing context");
                        }
                    }));
            f.get();
            Object leftover = pool.submit(() -> REQUEST_CONTEXT.get()).get();
            System.out.println("Worker ThreadLocal after request cleanup: " + leftover);
        } finally {
            pool.shutdown();
        }
    }
}

