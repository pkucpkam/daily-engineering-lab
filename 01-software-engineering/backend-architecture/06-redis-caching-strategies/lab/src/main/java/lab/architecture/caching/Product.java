package lab.architecture.caching;

/** Dữ liệu đọc nhiều. {@code version} tăng 1 mỗi lần ghi — nhờ nó mới biết bản nào trong cache là cũ. */
public record Product(long id, String name, long price, long version, double avgStars, long reviewCount) {
}
