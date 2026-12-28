package lab.performance.profiling;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Profiler lấy mẫu "kiểu cũ": cứ {@code intervalMs} gọi ThreadMXBean.dumpAllThreads() và đếm.
 * - Mode WALL: đếm mọi thread worker bất kể trạng thái → thấy cả thời gian CHỜ (lock, sleep, I/O).
 * - Mode CPU : chỉ đếm thread RUNNABLE → xấp xỉ CPU profile.
 * Lưu ý: dumpAllThreads() phải đưa JVM về SAFEPOINT để chụp stack → mẫu bị lệch về các điểm safepoint
 * (safepoint bias). Dùng để HỌC; số liệu thật hãy dùng JFR hoặc async-profiler.
 * Xuất định dạng "collapsed stacks" (frame;frame;frame count) — đầu vào chuẩn của flamegraph.pl / speedscope.
 */
public final class PoorMansSampler implements AutoCloseable {

    public enum Mode { WALL, CPU }

    private final Map<String, Integer> wall = new HashMap<>();
    private final Map<String, Integer> cpu = new HashMap<>();
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final Thread thread;
    private final String threadPrefix;

    public PoorMansSampler(String threadPrefix, long intervalMs) {
        this.threadPrefix = threadPrefix;
        this.thread = Thread.ofPlatform().daemon().name("poor-mans-sampler").start(() -> {
            while (running.get()) {
                sampleOnce();
                try {
                    Thread.sleep(intervalMs);
                } catch (InterruptedException e) {
                    return;
                }
            }
        });
    }

    private void sampleOnce() {
        // ThreadInfo chụp stack và trạng thái CÙNG lúc. Gọi getAllStackTraces() rồi mới hỏi getState()
        // thì thread có thể đã đổi trạng thái, và mẫu "đang chờ" bị đếm nhầm vào CPU.
        for (ThreadInfo t : ManagementFactory.getThreadMXBean().dumpAllThreads(false, false, 40)) {
            if (!t.getThreadName().startsWith(threadPrefix) || t.getStackTrace().length == 0) continue;
            String stack = collapse(t.getStackTrace());
            synchronized (this) {
                wall.merge(stack, 1, Integer::sum);
                if (t.getThreadState() == Thread.State.RUNNABLE) cpu.merge(stack, 1, Integer::sum);
            }
        }
    }

    /** Stack từ gốc → lá, mỗi frame "Class.method", nối bằng ';' (giữ tối đa 40 frame gần lá). */
    static String collapse(StackTraceElement[] st) {
        StringBuilder sb = new StringBuilder();
        int from = Math.min(st.length - 1, 39);
        for (int i = from; i >= 0; i--) {
            String cls = st[i].getClassName();
            sb.append(cls.substring(cls.lastIndexOf('.') + 1)).append('.').append(st[i].getMethodName());
            if (i > 0) sb.append(';');
        }
        return sb.toString();
    }

    public synchronized Map<String, Integer> stacks(Mode m) {
        return new HashMap<>(m == Mode.WALL ? wall : cpu);
    }

    /**
     * % mẫu có chứa frame khớp {@code frameFragment} ở BẤT KỲ đâu trong stack ("total" / inclusive) —
     * tương ứng độ RỘNG của khung đó trên flame graph.
     */
    public synchronized double inclusivePercent(Mode m, String frameFragment) {
        Map<String, Integer> src = m == Mode.WALL ? wall : cpu;
        int total = src.values().stream().mapToInt(Integer::intValue).sum();
        int hit = src.entrySet().stream().filter(e -> e.getKey().contains(frameFragment))
                .mapToInt(Map.Entry::getValue).sum();
        return total == 0 ? 0 : 100.0 * hit / total;
    }

    public void writeCollapsed(Mode m, Path out) throws IOException {
        Files.createDirectories(out.getParent());
        String body = stacks(m).entrySet().stream()
                .map(e -> e.getKey() + " " + e.getValue())
                .collect(Collectors.joining("\n"));
        Files.writeString(out, body + "\n");
    }

    @Override
    public void close() throws InterruptedException {
        running.set(false);
        thread.interrupt();
        thread.join();
    }
}
