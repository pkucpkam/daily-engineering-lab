package lab.incident.metaspace.warapp;

import java.util.function.BiFunction;

/**
 * Gói lớp đại diện cho các bean/servlet/handler bên trong một file WAR được nạp riêng
 * bởi mỗi {@code ChildFirstWarClassLoader} ở từng lần redeploy.
 *
 * <p>Mỗi lần deploy tạo ra một bản {@code WarBillingBundle.class} mới kèm trường tĩnh
 * {@code CURRENT_CONTEXT} riêng của bản WAR đó — giống hệt servlet filter / security context
 * trong ứng dụng deploy lên JBoss/Tomcat.
 */
public final class WarBillingBundle implements BiFunction<String, Boolean, String> {

    public static final class Step01Validator { String tag() { return "v1"; } }
    public static final class Step02TaxPolicy { String tag() { return "v2"; } }
    public static final class Step03DiscountPolicy { String tag() { return "v3"; } }
    public static final class Step04CurrencyMapper { String tag() { return "v4"; } }
    public static final class Step05InvoiceFormatter { String tag() { return "v5"; } }
    public static final class Step06LedgerMapper { String tag() { return "v6"; } }
    public static final class Step07AuditSerializer { String tag() { return "v7"; } }
    public static final class Step08FeeCalculator { String tag() { return "v8"; } }
    public static final class Step09SettlementRule { String tag() { return "v9"; } }
    public static final class Step10DispatchHook { String tag() { return "v10"; } }

    private static final ThreadLocal<WarBillingBundle> CURRENT_CONTEXT = new ThreadLocal<>();

    private final String deploymentVersion;

    public WarBillingBundle(String deploymentVersion) {
        this.deploymentVersion = deploymentVersion;
    }

    @Override
    public String apply(String requestId, Boolean cleanAfterRequest) {
        CURRENT_CONTEXT.set(this);
        try {
            String fingerprint = new Step01Validator().tag()
                    + new Step02TaxPolicy().tag()
                    + new Step03DiscountPolicy().tag()
                    + new Step04CurrencyMapper().tag()
                    + new Step05InvoiceFormatter().tag()
                    + new Step06LedgerMapper().tag()
                    + new Step07AuditSerializer().tag()
                    + new Step08FeeCalculator().tag()
                    + new Step09SettlementRule().tag()
                    + new Step10DispatchHook().tag();
            return CURRENT_CONTEXT.get().deploymentVersion + ":" + requestId + ":" + fingerprint;
        } finally {
            if (Boolean.TRUE.equals(cleanAfterRequest)) {
                CURRENT_CONTEXT.remove();
            }
        }
    }
}
