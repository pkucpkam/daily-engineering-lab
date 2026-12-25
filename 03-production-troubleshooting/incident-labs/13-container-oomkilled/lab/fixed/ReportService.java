import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;

/** BẢN ĐÃ SỬA. Service xuất báo cáo: mỗi khách hàng một "phiên" gồm bộ đệm I/O và pool thread. Chạy: java ReportService.java [ms chờ] */
public class ReportService {
    static final class ExportSession {
        // Tài nguyên native dùng chung, số lượng cố định, không phụ thuộc số khách hàng.
        static final int PARALLEL_EXPORTS = 4;
        static final ExecutorService writers = Executors.newFixedThreadPool(8);
        static final BlockingQueue<ByteBuffer> buffers = new ArrayBlockingQueue<>(PARALLEL_EXPORTS);
        static { for (int i = 0; i < PARALLEL_EXPORTS; i++) buffers.add(ByteBuffer.allocateDirect(2 * 1024 * 1024)); }

        void export(String customer) throws Exception {
            ByteBuffer ioBuffer = buffers.take();
            try { write(ioBuffer.clear()); } finally { buffers.add(ioBuffer); }
        }
        private void write(ByteBuffer ioBuffer) throws Exception {
            List<Future<?>> parts = new ArrayList<>();
            for (int part = 0; part < 4; part++) parts.add(writers.submit(() -> recurse(400)));
            for (Future<?> part : parts) part.get();
        }
        private int recurse(int depth) { return depth == 0 ? 0 : 1 + recurse(depth - 1); }
    }

    public static void main(String[] args) throws Exception {
        Runtime runtime = Runtime.getRuntime();
        System.out.println("pid=" + ProcessHandle.current().pid() + " maxHeap=" + (runtime.maxMemory() >> 20) + "MB");
        for (int i = 1; i <= 100; i++) {
            String customer = "customer-" + i;
            new ExportSession().export(customer);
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
