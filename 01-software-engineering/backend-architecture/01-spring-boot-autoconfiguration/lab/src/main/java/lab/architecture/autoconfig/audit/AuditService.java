package lab.architecture.autoconfig.audit;

import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** API mà ứng dụng dùng: audit.record("ORDER_CREATED", Map.of("orderId", "42")). */
public class AuditService {
    private final AuditSink sink;
    private final AuditProperties props;

    public AuditService(AuditSink sink, AuditProperties props) {
        this.sink = sink;
        this.props = props;
    }

    public void record(String action, Map<String, String> fields) {
        String body = new TreeMap<>(fields).entrySet().stream()
                .map(e -> e.getKey() + "=" + (props.maskFields().contains(e.getKey()) ? "***" : e.getValue()))
                .collect(Collectors.joining(" "));
        sink.write("[" + props.application() + "] " + action + (body.isEmpty() ? "" : " " + body));
    }

    public AuditSink sink() {
        return sink;
    }
}
