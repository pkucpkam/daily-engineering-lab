package lab.architecture.autoconfig.audit;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Sink giữ sự kiện trong bộ nhớ (dùng cho test / demo). Bật bằng lab.audit.sink=memory. */
public class InMemoryAuditSink implements AuditSink {
    private final List<String> lines = new CopyOnWriteArrayList<>();

    @Override
    public void write(String line) {
        lines.add(line);
    }

    public List<String> lines() {
        return List.copyOf(lines);
    }
}
