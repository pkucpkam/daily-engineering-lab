package lab.architecture.caching;

public record CacheStats(long hits, long misses, long errors) {
    public CacheStats minus(CacheStats earlier) {
        return new CacheStats(hits - earlier.hits, misses - earlier.misses, errors - earlier.errors);
    }

    /** Lỗi Redis cũng dẫn tới một lần đọc DB, nên tính vào mẫu số. */
    public double hitRate() {
        long total = hits + misses + errors;
        return total == 0 ? 0 : (double) hits / total;
    }
}
