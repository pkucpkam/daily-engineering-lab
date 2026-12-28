package lab.architecture.ddd.domain;

/** Value object: bất biến, so sánh theo giá trị, tự giữ luật của mình. */
public record Money(long amount, String currency) {
    public Money {
        if (amount < 0) throw new IllegalArgumentException("số tiền âm");
        if (currency == null || currency.length() != 3) throw new IllegalArgumentException("mã tiền tệ sai");
    }

    public static Money vnd(long amount) { return new Money(amount, "VND"); }

    public Money plus(Money other) {
        if (!currency.equals(other.currency)) throw new IllegalArgumentException("khác loại tiền");
        return new Money(Math.addExact(amount, other.amount), currency);
    }

    public Money times(int quantity) { return new Money(Math.multiplyExact(amount, (long) quantity), currency); }

    public boolean isGreaterThan(Money other) {
        if (!currency.equals(other.currency)) throw new IllegalArgumentException("khác loại tiền");
        return amount > other.amount;
    }
}
