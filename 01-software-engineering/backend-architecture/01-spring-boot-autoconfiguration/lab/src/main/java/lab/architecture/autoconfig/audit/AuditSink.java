package lab.architecture.autoconfig.audit;

/** Nơi ghi một sự kiện audit. Ứng dụng có thể tự cung cấp bean AuditSink để thay cái mặc định. */
public interface AuditSink {
    void write(String line);
}
