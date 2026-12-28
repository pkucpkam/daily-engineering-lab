package lab.security.spring;

import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class OrderController {
    private final OrderService service;

    OrderController(OrderService service) { this.service = service; }

    @GetMapping("/public/health")
    String health() { return "ok"; }

    @GetMapping("/orders/insecure/{id}")
    Order insecure(@PathVariable long id) { return service.findInsecure(id); }

    @GetMapping("/orders/{id}")
    Order get(@PathVariable long id, Authentication user) { return service.find(id, user); }

    @PostMapping("/orders/{id}/approve")
    Order approve(@PathVariable long id, Authentication user) { return service.approve(id, user); }

    /** Endpoint mới mà người viết quên khai báo quyền. */
    @GetMapping("/reports/revenue")
    String forgotten() { return "bí mật"; }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    void notFound() { }
}
