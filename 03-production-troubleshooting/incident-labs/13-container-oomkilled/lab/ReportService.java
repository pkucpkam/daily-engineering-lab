import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;

/** Service xuất báo cáo: mỗi khách hàng một "phiên" gồm bộ đệm I/O và pool thread. Chạy: java ReportService.java [ms chờ] */
public class ReportService {
    static final class ExportSession {
        final ByteBuffer ioBuffer = ByteBuffer.allocateDirect(2 * 1024 * 1024);
        final ExecutorService writers = Executors.newFixedThreadPool(4);

        void export(String customer) throws Exception {
            List<Future<?>> parts = new ArrayList<>();
            for (int part = 0; part < 4; part++) parts.add(writers.submit(() -> recurse(400)));
            for (Future<?> part : parts) part.get();
        }
        private int recurse(int depth) { return depth == 0 ? 0 : 1 + recurse(depth - 1); }
    }

    static final Map<String, ExportSession> sessions = new ConcurrentHashMap<>();

    public static void main(String[] args) throws Exception {
        Runtime runtime = Runtime.getRuntime();
        System.out.println("pid=" + ProcessHandle.current().pid() + " maxHeap=" + (runtime.maxMemory() >> 20) + "MB");
        for (int i = 1; i <= 100; i++) {
            String customer = "customer-" + i;
            sessions.computeIfAbsent(customer, key -> new ExportSession()).export(customer);
            if (i % 20 == 0) {
                System.gc();
                System.out.printf("exports=%3d heapUsed=%3dMB threads=%4d%n", i,
                        (runtime.totalMemory() - runtime.freeMemory()) >> 20, Thread.activeCount());
            }
            Thread.sleep(20);
        }
        System.out.println("xong, giữ tiến trình để quan sát");
        Thread.sleep(args.length > 0 ? Long.parseLong(args[0]) : 600_000);
        System.exit(0);
    }
}
