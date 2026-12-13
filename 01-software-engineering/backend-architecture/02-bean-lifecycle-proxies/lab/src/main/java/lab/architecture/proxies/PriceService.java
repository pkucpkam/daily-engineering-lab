package lab.architecture.proxies;

/** Class (không interface) để minh họa CGLIB: method final, self-invocation. */
public class PriceService {
    private final String currency;

    public PriceService() {
        this("VND");
    }

    public PriceService(String currency) {
        this.currency = currency;
    }

    public String quote(long amount) {
        return format(amount);                 // self-invocation: gọi qua "this", KHÔNG qua proxy
    }

    public String format(long amount) {
        return amount + " " + currency;
    }

    public final String finalQuote(long amount) {
        // CGLIB không override được method final → lời gọi chạy thẳng trên object proxy,
        // mà field của object proxy chưa bao giờ được khởi tạo (Objenesis bỏ qua constructor) → currency = null
        return amount + " " + currency;
    }
}
