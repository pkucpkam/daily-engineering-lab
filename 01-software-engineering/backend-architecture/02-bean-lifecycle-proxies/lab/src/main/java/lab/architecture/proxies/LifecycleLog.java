package lab.architecture.proxies;

import java.util.ArrayList;
import java.util.List;

/** Ghi lại thứ tự các bước vòng đời để test và runner in ra. */
public final class LifecycleLog {
    private final List<String> events = new ArrayList<>();

    public synchronized void add(String event) {
        events.add(event);
    }

    public synchronized List<String> events() {
        return List.copyOf(events);
    }
}
