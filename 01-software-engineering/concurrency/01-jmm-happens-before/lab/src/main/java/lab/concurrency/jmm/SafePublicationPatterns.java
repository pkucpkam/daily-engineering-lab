package lab.concurrency.jmm;

/**
 * So sánh 2 mẫu Singleton an toàn theo JMM (và Safe Publication với trường final):
 * 1) Double-Checked Locking chuẩn (BẮT BUỘC có volatile).
 * 2) Initialization-on-demand Holder Idiom (an toàn nhờ khóa khởi tạo lớp của JVM Spec §12.4.2).
 */
public final class SafePublicationPatterns {

    public static final class SafeDclConfig {
        private static volatile SafeDclConfig instance;
        private final String endpoint;
        private final int timeoutMs;

        private SafeDclConfig(String endpoint, int timeoutMs) {
            this.endpoint = endpoint;
            this.timeoutMs = timeoutMs;
        }

        public static SafeDclConfig getInstance() {
            SafeDclConfig local = instance; // Đọc volatile 1 lần vào biến cục bộ để giảm chi phí barrier
            if (local == null) {
                synchronized (SafeDclConfig.class) {
                    local = instance;
                    if (local == null) {
                        local = new SafeDclConfig("https://payments.internal", 2000);
                        instance = local;
                    }
                }
            }
            return local;
        }

        public String endpoint() {
            return endpoint;
        }

        public int timeoutMs() {
            return timeoutMs;
        }
    }

    public static final class HolderConfig {
        private final String region;

        private HolderConfig() {
            this.region = "ap-southeast-1";
        }

        private static final class Holder {
            private static final HolderConfig INSTANCE = new HolderConfig();
        }

        public static HolderConfig getInstance() {
            return Holder.INSTANCE;
        }

        public String region() {
            return region;
        }
    }
}
