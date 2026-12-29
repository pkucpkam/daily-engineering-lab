import java.util.Locale;

/** So tổng chi phí tự làm và mua trong ba năm. Đơn vị: triệu đồng. Chạy: java BuildVsBuy.java */
public class BuildVsBuy {
    /** @param upfront tháng công ban đầu; @param monthly tháng công nuôi hệ mỗi tháng */
    record Option(String name, double upfrontPersonMonths, double monthlyPersonMonths, double monthlyFee) {
        double totalAfter(int months, double personMonthCost, double overrun) {
            return upfrontPersonMonths * overrun * personMonthCost + months * (monthlyPersonMonths * personMonthCost + monthlyFee);
        }
    }

    static final Option BUILD = new Option("tự làm", 6, 0.5, 5);
    static final Option BUY = new Option("mua", 1, 0.1, 45);

    /** Tháng đầu tiên mà tự làm rẻ hơn, hoặc -1 nếu không có trong 5 năm. */
    static int breakEven(double personMonthCost, double overrun) {
        for (int month = 1; month <= 60; month++) {
            if (BUILD.totalAfter(month, personMonthCost, overrun) < BUY.totalAfter(month, personMonthCost, 1)) return month;
        }
        return -1;
    }

    static void print(String name, double personMonthCost, double overrun) {
        int month = breakEven(personMonthCost, overrun);
        System.out.printf(Locale.ROOT, "%-44s tự làm %5.0f, mua %5.0f, hòa vốn: %s%n", name,
                BUILD.totalAfter(36, personMonthCost, overrun), BUY.totalAfter(36, personMonthCost, 1),
                month < 0 ? "không có trong 5 năm" : "tháng " + month);
    }

    public static void main(String[] args) {
        print("tháng công 40, đúng ước lượng", 40, 1);
        print("tháng công 40, làm chậm gấp đôi", 40, 2);
        print("tháng công 60, đúng ước lượng", 60, 1);
        print("tháng công 80, đúng ước lượng", 80, 1);
    }
}
