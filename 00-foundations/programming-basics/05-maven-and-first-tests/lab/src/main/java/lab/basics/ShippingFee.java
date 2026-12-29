package lab.basics;

/** Phí giao hàng: đơn từ 500.000 đ miễn phí; còn lại 20.000 đ, cộng 5.000 đ cho mỗi kg sau kg đầu. */
public final class ShippingFee {
    static final long FREE_FROM = 500_000;

    private ShippingFee() {}

    public static long of(long orderTotal, int weightKg) {
        if (orderTotal < 0 || weightKg <= 0) {
            throw new IllegalArgumentException("Tổng tiền không âm và cân nặng phải lớn hơn 0");
        }
        if (orderTotal >= FREE_FROM) {
            return 0;
        }
        return 20_000 + 5_000L * (weightKg - 1);
    }
}
