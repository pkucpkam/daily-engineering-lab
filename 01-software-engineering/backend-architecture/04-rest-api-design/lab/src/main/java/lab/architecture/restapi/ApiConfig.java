package lab.architecture.restapi;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ApiConfig {
    @Bean
    OrderStore orderStore() {
        return new OrderStore();
    }

    @Bean
    PaymentGateway paymentGateway() {
        return new PaymentGateway(Long.getLong("lab.paymentLatencyMs", 50));
    }

    @Bean
    IdempotencyStore idempotencyStore() {
        return new IdempotencyStore();
    }
}
