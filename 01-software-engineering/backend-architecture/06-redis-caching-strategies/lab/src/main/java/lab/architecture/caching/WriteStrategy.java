package lab.architecture.caching;

/** Bốn cách phối hợp ghi DB và cache. Mỗi {@code repository.updatePrice} tự commit (autocommit). */
public enum WriteStrategy {
    UPDATE_DB_THEN_SET_CACHE {
        @Override
        void write(ProductRepository repository, ProductCache cache, long id, long price) {
            repository.updatePrice(id, price);
            repository.find(id).ifPresent(cache::put);
        }
    },
    DELETE_CACHE_THEN_UPDATE_DB {
        @Override
        void write(ProductRepository repository, ProductCache cache, long id, long price) {
            cache.evict(id);
            repository.updatePrice(id, price);
        }
    },
    UPDATE_DB_THEN_DELETE_CACHE {
        @Override
        void write(ProductRepository repository, ProductCache cache, long id, long price) {
            repository.updatePrice(id, price);
            cache.evict(id);
        }
    },
    /** Write-through có version: cả writer lẫn reader đều chỉ được ghi đè bản CŨ hơn. */
    VERSIONED_SET {
        @Override
        void write(ProductRepository repository, ProductCache cache, long id, long price) {
            repository.updatePrice(id, price);
            repository.find(id).ifPresent(cache::putIfNewer);
        }

        @Override
        void fill(ProductCache cache, Product loaded) {
            cache.putIfNewer(loaded);
        }
    };

    abstract void write(ProductRepository repository, ProductCache cache, long id, long price);

    void fill(ProductCache cache, Product loaded) {
        cache.put(loaded);
    }

    void read(ProductRepository repository, ProductCache cache, long id) {
        if (cache.get(id).isEmpty()) {
            repository.find(id).ifPresent(product -> fill(cache, product));
        }
    }
}
