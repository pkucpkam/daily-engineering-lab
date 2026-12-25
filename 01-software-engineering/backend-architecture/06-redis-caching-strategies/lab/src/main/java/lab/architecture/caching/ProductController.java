package lab.architecture.caching;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ProductController {
    record PriceRequest(long price) {
    }

    private final ProductService service;
    private final ProductCache cache;
    private final ProductRepository repository;

    ProductController(ProductService service, ProductCache cache, ProductRepository repository) {
        this.service = service;
        this.cache = cache;
        this.repository = repository;
    }

    @GetMapping("/products/{id}")
    ResponseEntity<Product> get(@PathVariable long id) {
        return ResponseEntity.of(service.find(id));
    }

    @PutMapping("/products/{id}/price")
    ResponseEntity<Void> changePrice(@PathVariable long id, @RequestBody PriceRequest request) {
        return service.changePrice(id, request.price())
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @GetMapping("/cache-stats")
    Map<String, Object> stats() {
        CacheStats stats = cache.stats();
        return Map.of("hits", stats.hits(), "misses", stats.misses(), "errors", stats.errors(),
                "hitRate", stats.hitRate(), "dbReads", repository.readCount());
    }
}
