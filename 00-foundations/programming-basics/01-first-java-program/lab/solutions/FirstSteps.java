/** Điền thân từng hàm rồi chạy lại: java FirstSteps.java */
public class FirstSteps {

    /** Tổng các số chẵn từ 1 tới n. n = 10 thì ra 30. */
    static int sumEven(int n) {
        int sum = 0;
        for (int i = 2; i <= n; i += 2) {
            sum += i;
        }
        return sum;
    }

    /** "Giỏi" từ 8 trở lên, "Đạt" từ 5, còn lại "Trượt". */
    static String grade(double score) {
        if (score >= 8) {
            return "Giỏi";
        } else if (score >= 5) {
            return "Đạt";
        }
        return "Trượt";
    }

    /** Số nguyên tố chỉ chia hết cho 1 và chính nó. 1 không phải số nguyên tố. */
    static boolean isPrime(int n) {
        if (n < 2) {
            return false;
        }
        for (int i = 2; (long) i * i <= n; i++) {
            if (n % i == 0) {
                return false;
            }
        }
        return true;
    }

    /** Giảm giá theo phần trăm, tiền là số nguyên đồng. 199.000 giảm 15% còn 169.150. */
    static long discounted(long price, int percent) {
        return price - price * percent / 100;
    }

    /** Đếm một ký tự xuất hiện mấy lần. */
    static int count(String text, char wanted) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == wanted) {
                count++;
            }
        }
        return count;
    }

    public static void main(String[] args) {
        check("sumEven(10)", sumEven(10), 30);
        check("sumEven(1)", sumEven(1), 0);
        check("grade(8.0)", grade(8.0), "Giỏi");
        check("grade(5.0)", grade(5.0), "Đạt");
        check("grade(4.9)", grade(4.9), "Trượt");
        check("isPrime(1)", isPrime(1), false);
        check("isPrime(2)", isPrime(2), true);
        check("isPrime(49)", isPrime(49), false);
        check("isPrime(97)", isPrime(97), true);
        check("discounted(199000, 15)", discounted(199_000, 15), 169_150L);
        check("count(banana, a)", count("banana", 'a'), 3);
        System.out.println(passed + "/" + total);
    }

    static int passed;
    static int total;

    /** So kết quả của bạn với kết quả đúng. Không cần hiểu hàm này trong buổi đầu. */
    static void check(String name, Object actual, Object expected) {
        total++;
        boolean ok = java.util.Objects.equals(actual, expected);
        if (ok) passed++;
        System.out.println((ok ? "OK    " : "SAI   ") + name + (ok ? "" : "  -> bạn ra " + actual + ", đúng là " + expected));
    }
}
