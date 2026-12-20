package lab.architecture.errors;

import java.util.List;

/** Hằng số chung về versioning của API. */
public final class OrdersApi {
    public static final String VERSION_HEADER = "API-Version";
    public static final List<String> SUPPORTED_VERSIONS = List.of("1", "2");

    /** v1 hết hạn ngày này (RFC 8594 Sunset — HTTP-date). */
    public static final String V1_SUNSET = "Wed, 30 Jun 2027 23:59:59 GMT";
    /** v1 bị deprecated từ 2026-12-01T00:00:00Z (RFC 9745 Deprecation — structured field Date, giây Unix). */
    public static final String V1_DEPRECATION = "@1764547200";

    private OrdersApi() {
    }
}
