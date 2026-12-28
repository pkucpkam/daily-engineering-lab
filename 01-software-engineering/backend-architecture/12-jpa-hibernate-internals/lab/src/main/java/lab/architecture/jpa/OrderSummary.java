package lab.architecture.jpa;

/** Projection cho màn hình danh sách: không phải entity, không vào persistence context. */
public record OrderSummary(Long id, String customerName, String status, long lineCount) { }
