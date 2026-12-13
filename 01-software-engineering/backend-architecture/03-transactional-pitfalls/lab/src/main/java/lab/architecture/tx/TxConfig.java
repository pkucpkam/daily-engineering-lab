package lab.architecture.tx;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Bean của lab. DataSource, JdbcTemplate, TransactionManager và proxy @Transactional do auto-config của Boot tạo. */
@Configuration(proxyBeanMethods = false)
public class TxConfig {

    @Bean
    OrderRepository orderRepository(JdbcTemplate jdbc) {
        return new OrderRepository(jdbc);
    }

    @Bean
    OrderService orderService(OrderRepository r) {
        return new OrderService(r);
    }

    @Bean
    AuditService auditService(OrderRepository r) {
        return new AuditService(r);
    }

    @Bean
    CheckoutService checkoutService(OrderRepository r, AuditService a) {
        return new CheckoutService(r, a);
    }

    @Bean
    ReportService reportService(OrderRepository r) {
        return new ReportService(r);
    }

    @Bean
    PartnerClient partnerClient() {
        return new PartnerClient(Long.getLong("lab.partnerLatencyMs", 300));
    }

    @Bean
    PaymentService paymentService(OrderRepository r, PartnerClient p, TransactionTemplate tx) {
        return new PaymentService(r, p, tx);
    }
}
