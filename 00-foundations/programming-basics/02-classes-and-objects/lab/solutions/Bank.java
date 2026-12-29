import java.util.ArrayList;
import java.util.List;

/** Điền các chỗ TODO rồi chạy lại: java Bank.java */
public class Bank {

    /** Tài khoản tự bảo vệ quy tắc của nó: số dư không bao giờ âm. */
    static class Account {
        private final String owner;
        private long balance;
        private final List<String> history = new ArrayList<>();

        Account(String owner, long openingBalance) {
            if (openingBalance < 0) {
                throw new IllegalArgumentException("Số dư ban đầu không được âm");
            }
            this.owner = owner;
            this.balance = openingBalance;
        }

        void deposit(long amount) {
            requirePositive(amount);
            balance += amount;
            history.add("+" + amount);
        }

        void withdraw(long amount) {
            requirePositive(amount);
            if (amount > balance) {
                throw new IllegalStateException("Không đủ tiền: còn " + balance);
            }
            balance -= amount;
            history.add("-" + amount);
        }

        private static void requirePositive(long amount) {
            if (amount <= 0) {
                throw new IllegalArgumentException("Số tiền phải lớn hơn 0");
            }
        }

        long balance() {
            return balance;
        }

        String owner() {
            return owner;
        }

        /** Trả bản sao, để bên ngoài không sửa được lịch sử. */
        List<String> history() {
            return List.copyOf(history);
        }
    }

    /** Một việc, nhiều cách làm. */
    interface FeePolicy {
        long feeFor(long amount);
    }

    static class FlatFee implements FeePolicy {
        public long feeFor(long amount) {
            return 1_000;
        }
    }

    /** 1%, tối thiểu 2.000. */
    static class PercentFee implements FeePolicy {
        public long feeFor(long amount) {
            return Math.max(2_000, amount / 100);
        }
    }

    /** Không có if nào hỏi "phí loại gì": đối tượng tự biết. */
    static void transfer(Account from, Account to, long amount, FeePolicy policy) {
        from.withdraw(amount + policy.feeFor(amount));
        to.deposit(amount);
    }

    public static void main(String[] args) {
        Account an = new Account("An", 100_000);
        Account binh = new Account("Bình", 0);

        an.deposit(50_000);
        check("nạp 50.000", an.balance(), 150_000L);
        check("rút quá số dư bị chặn", failure(() -> an.withdraw(999_999)), "IllegalStateException");
        check("nạp số âm bị chặn", failure(() -> an.deposit(-5)), "IllegalArgumentException");
        check("số dư không đổi sau hai lần bị chặn", an.balance(), 150_000L);

        transfer(an, binh, 40_000, new FlatFee());
        check("An sau khi chuyển, phí cố định", an.balance(), 109_000L);
        check("Bình nhận đủ", binh.balance(), 40_000L);
        transfer(an, binh, 50_000, new PercentFee());
        check("An sau khi chuyển, phí phần trăm", an.balance(), 57_000L);
        transfer(an, binh, 1_000, amount -> 0);
        check("chính sách mới viết ngay tại chỗ", an.balance(), 56_000L);

        check("bên ngoài không sửa được lịch sử", failure(() -> an.history().clear()), "UnsupportedOperationException");
        check("lịch sử của Bình", binh.history(), List.of("+40000", "+50000", "+1000"));
        System.out.println(passed + "/" + total);
    }

    /** Tên lỗi mà hành động ném ra, hoặc "không lỗi". */
    static String failure(Runnable action) {
        try {
            action.run();
            return "không lỗi";
        } catch (RuntimeException e) {
            return e.getClass().getSimpleName();
        }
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
