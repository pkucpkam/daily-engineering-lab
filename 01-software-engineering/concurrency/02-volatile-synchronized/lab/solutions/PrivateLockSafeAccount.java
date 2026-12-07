package lab.concurrency.monitor.solutions;

/**
 * Lời giải tham khảo E7/E8: Khóa riêng tư (Private Lock Object) thay cho synchronized(this) / static synchronized
 * để ngăn code bên ngoài vô tình khóa nhầm lên chính instance/Class object của service gây deadlock.
 */
public final class PrivateLockSafeAccount {

    private final Object balanceLock = new Object();
    private long balanceCents;

    public PrivateLockSafeAccount(long initialCents) {
        this.balanceCents = initialCents;
    }

    public void deposit(long cents) {
        if (cents <= 0) {
            throw new IllegalArgumentException("Deposit must be positive");
        }
        synchronized (balanceLock) {
            balanceCents += cents;
        }
    }

    public boolean withdraw(long cents) {
        if (cents <= 0) {
            throw new IllegalArgumentException("Withdraw must be positive");
        }
        synchronized (balanceLock) {
            if (balanceCents < cents) {
                return false;
            }
            balanceCents -= cents;
            return true;
        }
    }

    public long balance() {
        synchronized (balanceLock) {
            return balanceCents;
        }
    }

    public static void main(String[] args) {
        PrivateLockSafeAccount acc = new PrivateLockSafeAccount(10_000);
        acc.deposit(2_500);
        boolean ok = acc.withdraw(4_000);
        System.out.println("Withdraw 4000 ok=" + ok + " | balance=" + acc.balance());
    }
}
