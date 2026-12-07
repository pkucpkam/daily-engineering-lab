package lab.incident.heapleak;

/**
 * Ứng dụng giả lập order-dispatch-service để tái hiện sự cố heap OOM (buggy) hoặc kiểm chứng bản sửa (fixed).
 *
 * <p>Tham số: {@code --mode=buggy|fixed --requests=1500 --delayMs=2}
 */
public final class OrderDispatchServiceApp {

    public static void main(String[] args) throws InterruptedException {
        String mode = "buggy";
        int requests = 1_500;
        long delayMs = 2;

        for (String arg : args) {
            if (arg.startsWith("--mode=")) {
                mode = arg.substring("--mode=".length());
            } else if (arg.startsWith("--requests=")) {
                requests = Integer.parseInt(arg.substring("--requests=".length()));
            } else if (arg.startsWith("--delayMs=")) {
                delayMs = Long.parseLong(arg.substring("--delayMs=".length()));
            }
        }

        boolean fixed = "fixed".equalsIgnoreCase(mode);
        OrderDispatchEngine engine = new OrderDispatchEngine(fixed, 64);

        System.out.printf("Starting order-dispatch-service | mode=%s | maxHeap=%.1f MB | targetRequests=%d%n",
                mode, Runtime.getRuntime().maxMemory() / (1024.0 * 1024.0), requests);

        for (int i = 1; i <= requests; i++) {
            String orderId = "ORD-" + i;
            engine.processOrderRequest(orderId, 64 * 1024, 32 * 1024);

            if (i % 100 == 0) {
                Runtime rt = Runtime.getRuntime();
                long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
                System.out.printf("req=%4d | usedHeap=%3d MB | freeHeap=%3d MB | status=OK%n",
                        i, usedMb, rt.freeMemory() / (1024 * 1024));
            }
            if (delayMs > 0) {
                Thread.sleep(delayMs);
            }
        }
        System.out.printf("Completed all %d requests cleanly | mode=%s%n", requests, mode);
    }
}
