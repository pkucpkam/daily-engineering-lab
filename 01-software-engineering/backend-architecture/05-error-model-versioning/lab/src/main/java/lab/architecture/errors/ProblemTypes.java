package lab.architecture.errors;

import java.net.URI;

/**
 * "type" của Problem Details là mã lỗi ỔN ĐỊNH, máy đọc được — một phần của hợp đồng API như tên trường.
 * RFC 9457 khuyên type là URI trỏ tới tài liệu mô tả lỗi (người đọc mở được).
 */
public final class ProblemTypes {
    private static final String BASE = "https://api.example.com/problems/";

    public static final URI VALIDATION = URI.create(BASE + "validation-error");
    public static final URI MALFORMED_REQUEST = URI.create(BASE + "malformed-request");
    public static final URI ORDER_NOT_FOUND = URI.create(BASE + "order-not-found");
    public static final URI UNKNOWN_PRODUCT = URI.create(BASE + "unknown-product");
    public static final URI INSUFFICIENT_STOCK = URI.create(BASE + "insufficient-stock");
    public static final URI NOT_REPRESENTABLE = URI.create(BASE + "not-representable-in-version");
    public static final URI UNSUPPORTED_API_VERSION = URI.create(BASE + "unsupported-api-version");
    public static final URI DEPENDENCY_UNAVAILABLE = URI.create(BASE + "dependency-unavailable");
    public static final URI INTERNAL = URI.create(BASE + "internal-error");

    private ProblemTypes() {
    }
}
