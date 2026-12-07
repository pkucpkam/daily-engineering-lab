package lab.concurrency.jmm;

/**
 * Tái hiện lỗi visibility kinh điển trong JMM:
 * Vòng lặp {@code while (!plainStop) { counter++; }} không có volatile / synchronized
 * sẽ bị JIT C2 tối ưu hoisting đọc biến plainStop một lần trước vòng lặp,
 * khiến worker thread lặp vô tận dù main thread đã gán {@code plainStop = true}!
 *
 * <p>Chạy chế độ standalone để JUnit có thể spawn tiến trình con ngắn và dọn sạch CPU sau 300ms.
 */
public final class VisibilityStopLoopDemo {

    private static boolean plainStop = false;
    private static volatile boolean volatileStop = false;

    public static boolean testPlainStopVisibility(long waitAfterSignalMs) throws InterruptedException {
        plainStop = false;
        Thread worker = new Thread(() -> {
            long counter = 0;
            while (!plainStop) {
                counter++;
            }
            if (counter < 0) {
                System.out.println(counter);
            }
        }, "plain-visibility-worker");
        worker.setDaemon(true);
        worker.start();

        // Đợi đủ lâu (~100ms) để JIT C2 biên dịch nóng vòng lặp và hoist plainStop
        Thread.sleep(100);
        plainStop = true;
        worker.join(waitAfterSignalMs);
        return !worker.isAlive(); // false = worker bị treo vĩnh viễn dù plainStop đã true!
    }

    public static boolean testVolatileStopVisibility(long waitAfterSignalMs) throws InterruptedException {
        volatileStop = false;
        Thread worker = new Thread(() -> {
            long counter = 0;
            while (!volatileStop) {
                counter++;
            }
            if (counter < 0) {
                System.out.println(counter);
            }
        }, "volatile-visibility-worker");
        worker.setDaemon(true);
        worker.start();

        Thread.sleep(100);
        volatileStop = true;
        worker.join(waitAfterSignalMs);
        return !worker.isAlive(); // true = worker nhìn thấy ngay và thoát tức thì!
    }

    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0] : "volatile";
        if ("plain".equals(mode)) {
            boolean exited = testPlainStopVisibility(350);
            System.out.println("PLAIN_STOP_EXITED=" + exited);
        } else {
            boolean exited = testVolatileStopVisibility(350);
            System.out.println("VOLATILE_STOP_EXITED=" + exited);
        }
    }
}
