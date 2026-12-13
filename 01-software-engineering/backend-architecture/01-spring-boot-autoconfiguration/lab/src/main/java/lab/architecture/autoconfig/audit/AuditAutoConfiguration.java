package lab.architecture.autoconfig.audit;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Auto-configuration của "audit starter".
 *
 * Được nạp vì có tên trong META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
 * (KHÔNG phải nhờ component scan — package này nằm ngoài package của ứng dụng).
 *
 * Quy tắc của một auto-configuration tốt:
 *  1. Có điều kiện ở mức class: chỉ bật khi thư viện liên quan có trên classpath và người dùng không tắt.
 *  2. Mọi bean đều @ConditionalOnMissingBean: người dùng định nghĩa bean cùng kiểu → auto-config lùi lại.
 *  3. Cấu hình qua @ConfigurationProperties, không hard-code.
 */
@AutoConfiguration
@ConditionalOnClass(AuditService.class)
@ConditionalOnProperty(prefix = "lab.audit", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(AuditProperties.class)
public class AuditAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(AuditSink.class)
    @ConditionalOnProperty(prefix = "lab.audit", name = "sink", havingValue = "memory")
    public InMemoryAuditSink inMemoryAuditSink() {
        return new InMemoryAuditSink();
    }

    // Thứ tự khai báo quan trọng: điều kiện OnMissingBean được đánh giá theo thứ tự đăng ký bean definition.
    // Nếu sink=memory thì bean phía trên đã được đăng ký → bean này lùi lại.
    @Bean
    @ConditionalOnMissingBean(AuditSink.class)
    public LoggingAuditSink loggingAuditSink() {
        return new LoggingAuditSink();
    }

    @Bean
    @ConditionalOnMissingBean
    public AuditService auditService(AuditSink sink, AuditProperties props) {
        return new AuditService(sink, props);
    }
}
