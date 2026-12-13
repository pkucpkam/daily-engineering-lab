package lab.architecture.restapi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * API orders mẫu. Chạy: mvn -q spring-boot:run   (hoặc exec:java) → http://localhost:8080/orders
 * Ví dụ:
 *   curl -i -X POST localhost:8080/orders -H "Content-Type: application/json" -H "Idempotency-Key: 7d1c..." \
 *        -d '{"customerId":"c-1","amount":250000}'
 */
@SpringBootApplication
public class OrdersApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(OrdersApiApplication.class, args);
    }
}
