package lab.architecture.errors;

/**
 * Exception nghiệp vụ KHÔNG biết gì về HTTP. Việc map sang status/type nằm ở một chỗ duy nhất:
 * GlobalExceptionHandler. Nhờ đó service dùng lại được ở batch job, consumer Kafka…
 */
final class DomainExceptions {
    private DomainExceptions() {
    }
}

class OrderNotFoundException extends RuntimeException {
    final String orderId;

    OrderNotFoundException(String orderId) {
        super("order " + orderId + " not found");
        this.orderId = orderId;
    }
}

class UnknownProductException extends RuntimeException {
    final String sku;

    UnknownProductException(String sku) {
        super("unknown sku " + sku);
        this.sku = sku;
    }
}

class InsufficientStockException extends RuntimeException {
    final String sku;
    final int requested;
    final int available;

    InsufficientStockException(String sku, int requested, int available) {
        super("insufficient stock for " + sku);
        this.sku = sku;
        this.requested = requested;
        this.available = available;
    }
}

class DependencyUnavailableException extends RuntimeException {
    final String dependency;
    final int retryAfterSeconds;

    DependencyUnavailableException(String dependency, int retryAfterSeconds) {
        super(dependency + " unavailable");
        this.dependency = dependency;
        this.retryAfterSeconds = retryAfterSeconds;
    }
}

class NotRepresentableException extends RuntimeException {
    final String orderId;
    final String version;
    final String successor;

    NotRepresentableException(String orderId, String version, String successor) {
        super("order " + orderId + " not representable in v" + version);
        this.orderId = orderId;
        this.version = version;
        this.successor = successor;
    }
}
