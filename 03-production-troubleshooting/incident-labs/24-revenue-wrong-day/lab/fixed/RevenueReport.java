import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Báo cáo doanh thu theo ngày. Sinh sẵn đơn hàng của ba ngày bán, giờ Việt Nam. */
public class RevenueReport {
    record Payment(Instant paidAt, long amount) {}

    /** Ngày bán hàng là khái niệm của nghiệp vụ, nên múi giờ phải nằm trong code nghiệp vụ. */
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public static void main(String[] args) {
        List<Payment> payments = samplePayments();
        Map<LocalDate, Long> revenue = new TreeMap<>();
        for (Payment payment : payments) {
            LocalDate day = payment.paidAt().atZone(BUSINESS_ZONE).toLocalDate();
            revenue.merge(day, payment.amount(), Long::sum);
        }
        print(revenue);
    }

    /** 01–03/11/2027: mỗi giờ một đơn 100.000 đ. Riêng 0h–2h ngày 02/11 có flash sale, mỗi giờ 2.000.000 đ. */
    private static List<Payment> samplePayments() {
        List<Payment> payments = new ArrayList<>();
        Instant firstMidnight = Instant.parse("2027-10-31T17:00:00Z");
        for (int hour = 0; hour < 72; hour++) {
            boolean flashSale = hour >= 24 && hour < 27;
            payments.add(new Payment(firstMidnight.plusSeconds(hour * 3600L + 60), flashSale ? 2_000_000 : 100_000));
        }
        return payments;
    }

    private static void print(Map<LocalDate, Long> revenue) {
        revenue.forEach((day, amount) -> System.out.printf("%s  %,12d%n", day, amount));
        System.out.printf("TOTAL       %,12d%n", revenue.values().stream().mapToLong(Long::longValue).sum());
    }
}
