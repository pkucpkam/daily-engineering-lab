import java.util.Locale;

/** Độ sẵn sàng của cả chuỗi. Chạy: java Availability.java */
public class Availability {
    static final double MINUTES_PER_MONTH = 30 * 24 * 60;

    /** Cần tất cả cùng sống: nhân với nhau. */
    static double allOf(double... parts) {
        double result = 1;
        for (double part : parts) result *= part;
        return result;
    }

    /** Chỉ cần một bản sống, với giả định các bản hỏng độc lập. */
    static double anyOf(double single, int copies) {
        return 1 - Math.pow(1 - single, copies);
    }

    /** Như trên, nhưng có một phần sự cố đánh sập mọi bản cùng lúc (cùng bản deploy, cùng cấu hình, cùng DNS). */
    static double anyOfWithSharedFailure(double single, int copies, double sharedShare) {
        double down = 1 - single;
        double shared = down * sharedShare;
        double independent = down * (1 - sharedShare);
        return (1 - shared) * (1 - Math.pow(independent, copies));
    }

    static void print(String name, double availability) {
        System.out.printf(Locale.ROOT, "%-52s %.4f%%  ~%.1f phút/tháng%n", name, availability * 100, (1 - availability) * MINUTES_PER_MONTH);
    }

    public static void main(String[] args) {
        double part = 0.999;
        print("1 thành phần 99,9%", part);
        print("5 thành phần nối tiếp", allOf(part, part, part, part, part));
        print("5 thành phần, 2 cái chuyển sang gọi bất đồng bộ", allOf(part, part, part));
        print("2 bản dự phòng, hỏng độc lập", anyOf(part, 2));
        print("2 bản dự phòng, 10% sự cố dùng chung", anyOfWithSharedFailure(part, 2, 0.10));
        print("3 bản dự phòng, 10% sự cố dùng chung", anyOfWithSharedFailure(part, 3, 0.10));
    }
}
