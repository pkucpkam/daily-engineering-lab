package lab.architecture.caching;

import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Cache-aside: ứng dụng tự điều phối giữa cache và DB. */
@Service
public class ProductService {
    private final ProductRepository repository;
    private final ProductCache cache;
    private final ApplicationEventPublisher events;

    ProductService(ProductRepository repository, ProductCache cache, ApplicationEventPublisher events) {
        this.repository = repository;
        this.cache = cache;
        this.events = events;
    }

    public Optional<Product> find(long id) {
        Optional<Product> cached = cache.get(id);
        if (cached.isPresent()) {
            return cached;
        }
        Optional<Product> loaded = repository.find(id);
        loaded.ifPresent(cache::put);
        return loaded;
    }

    @Transactional
    public boolean changePrice(long id, long newPrice) {
        boolean updated = repository.updatePrice(id, newPrice);
        if (updated) {
            events.publishEvent(new PriceChanged(id));
        }
        return updated;
    }

    /** Xóa SAU commit: xóa trước commit thì reader kịp nạp lại giá trị cũ từ DB (ARCH-03 §after-commit). */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void evictAfterCommit(PriceChanged event) {
        cache.evict(event.productId());
    }
}
