package lab.database.ssi;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Benchmark cho CD-01: nghiệp vụ chuyển tiền dưới các mức isolation / chiến lược.
 * Bất biến: tổng số dư không đổi, không tài khoản nào âm.
 * Chạy: mvn -q -DskipTests verify exec:java -Dexec.mainClass=lab.database.ssi.TransferBenchmark
 */
public final class TransferBenchmark {

    public enum Strategy {
        RC_READ_MODIFY_WRITE,   // READ COMMITTED, đọc → tính ở app → ghi (sai)
        RC_ATOMIC_UPDATE,       // READ COMMITTED, UPDATE ... SET balance = balance - ? WHERE balance >= ?
        RC_FOR_UPDATE_ORDERED,  // READ COMMITTED, SELECT ... FOR UPDATE theo thứ tự id
        RR_READ_MODIFY_WRITE,   // REPEATABLE READ + retry 40001
        SER_READ_MODIFY_WRITE   // SERIALIZABLE + retry 40001
    }

    public record Result(Strategy strategy, int accounts, double opsPerSec, long committed, long retries,
                         long deadlocks, long sumDrift, long negativeAccounts) {
        @Override
        public String toString() {
            return String.format("%-22s accounts=%-5d %7.0f tx/s committed=%6d retries=%6d deadlocks=%4d "
                    + "sumDrift=%7d negative=%d", strategy, accounts, opsPerSec, committed, retries, deadlocks,
                    sumDrift, negativeAccounts);
        }
    }

    static final long INITIAL = 1_000;

    private TransferBenchmark() {
    }

    static void reset(DataSource ds, int accounts) throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE IF EXISTS account");
            st.execute("CREATE TABLE account(id int PRIMARY KEY, balance bigint NOT NULL)");
            st.execute("INSERT INTO account SELECT g, " + INITIAL + " FROM generate_series(1, " + accounts + ") g");
            st.execute("VACUUM ANALYZE account");
        }
    }

    static boolean transfer(Connection c, Strategy s, int from, int to, long amt) throws SQLException {
        switch (s) {
            case RC_ATOMIC_UPDATE -> {
                try (PreparedStatement debit = c.prepareStatement(
                        "UPDATE account SET balance = balance - ? WHERE id = ? AND balance >= ?");
                     PreparedStatement credit = c.prepareStatement(
                             "UPDATE account SET balance = balance + ? WHERE id = ?")) {
                    // khóa theo thứ tự id để tránh deadlock: ghi tài khoản id nhỏ trước
                    if (from < to) {
                        debit.setLong(1, amt); debit.setInt(2, from); debit.setLong(3, amt);
                        if (debit.executeUpdate() == 0) {
                            return false;
                        }
                        credit.setLong(1, amt); credit.setInt(2, to); credit.executeUpdate();
                    } else {
                        credit.setLong(1, amt); credit.setInt(2, to); credit.executeUpdate();
                        debit.setLong(1, amt); debit.setInt(2, from); debit.setLong(3, amt);
                        if (debit.executeUpdate() == 0) {
                            c.rollback(); // hoàn tác phần credit
                            return false;
                        }
                    }
                    return true;
                }
            }
            case RC_FOR_UPDATE_ORDERED -> {
                try (PreparedStatement lock = c.prepareStatement(
                        "SELECT id, balance FROM account WHERE id IN (?, ?) ORDER BY id FOR UPDATE")) {
                    lock.setInt(1, from);
                    lock.setInt(2, to);
                    long fromBal = 0;
                    try (ResultSet rs = lock.executeQuery()) {
                        while (rs.next()) {
                            if (rs.getInt(1) == from) {
                                fromBal = rs.getLong(2);
                            }
                        }
                    }
                    return applyIfEnough(c, from, to, amt, fromBal);
                }
            }
            default -> { // đọc → tính ở app → ghi
                long fromBal;
                try (PreparedStatement read = c.prepareStatement("SELECT balance FROM account WHERE id = ?")) {
                    read.setInt(1, from);
                    try (ResultSet rs = read.executeQuery()) {
                        rs.next();
                        fromBal = rs.getLong(1);
                    }
                }
                return applyIfEnough(c, from, to, amt, fromBal);
            }
        }
    }

    /** Ghi giá trị tuyệt đối tính ở app — kiểu code ORM điển hình (entity.setBalance(...)). */
    static boolean applyIfEnough(Connection c, int from, int to, long amt, long fromBal) throws SQLException {
        if (fromBal < amt) {
            return false;
        }
        long toBal;
        try (PreparedStatement read = c.prepareStatement("SELECT balance FROM account WHERE id = ?")) {
            read.setInt(1, to);
            try (ResultSet rs = read.executeQuery()) {
                rs.next();
                toBal = rs.getLong(1);
            }
        }
        try (PreparedStatement w = c.prepareStatement("UPDATE account SET balance = ? WHERE id = ?")) {
            int first = Math.min(from, to);
            int second = Math.max(from, to);
            for (int id : new int[]{first, second}) {
                w.setLong(1, id == from ? fromBal - amt : toBal + amt);
                w.setInt(2, id);
                w.executeUpdate();
            }
        }
        return true;
    }

    public static Result run(DataSource ds, Strategy s, int accounts, int threads, long millis) throws Exception {
        reset(ds, accounts);
        int iso = switch (s) {
            case RR_READ_MODIFY_WRITE -> Connection.TRANSACTION_REPEATABLE_READ;
            case SER_READ_MODIFY_WRITE -> Connection.TRANSACTION_SERIALIZABLE;
            default -> Connection.TRANSACTION_READ_COMMITTED;
        };
        AtomicBoolean stop = new AtomicBoolean();
        AtomicLong committed = new AtomicLong();
        AtomicLong retries = new AtomicLong();
        AtomicLong deadlocks = new AtomicLong();
        ExecutorService ex = Executors.newFixedThreadPool(threads);
        List<Future<?>> fs = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            fs.add(ex.submit(() -> {
                try (Connection c = ds.getConnection()) {
                    c.setAutoCommit(false);
                    c.setTransactionIsolation(iso);
                    ThreadLocalRandom r = ThreadLocalRandom.current();
                    while (!stop.get()) {
                        int from = 1 + r.nextInt(accounts);
                        int to = 1 + r.nextInt(accounts - 1);
                        if (to >= from) {
                            to++;
                        }
                        long amt = 1 + r.nextInt(100);
                        while (!stop.get()) {
                            try {
                                transfer(c, s, from, to, amt);
                                c.commit();
                                committed.incrementAndGet();
                                break;
                            } catch (SQLException e) {
                                c.rollback();
                                if ("40001".equals(e.getSQLState())) {
                                    retries.incrementAndGet();
                                } else if ("40P01".equals(e.getSQLState())) {
                                    deadlocks.incrementAndGet();
                                } else {
                                    throw e;
                                }
                            }
                        }
                    }
                }
                return null;
            }));
        }
        long t0 = System.nanoTime();
        Thread.sleep(millis);
        stop.set(true);
        for (Future<?> f : fs) {
            f.get();
        }
        double secs = (System.nanoTime() - t0) / 1e9;
        ex.shutdown();
        long sum;
        long negative;
        try (Connection c = ds.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT sum(balance), count(*) FILTER (WHERE balance < 0) FROM account")) {
            rs.next();
            sum = rs.getLong(1);
            negative = rs.getLong(2);
        }
        return new Result(s, accounts, committed.get() / secs, committed.get(), retries.get(), deadlocks.get(),
                sum - INITIAL * accounts, negative);
    }

    public static void main(String[] args) throws Exception {
        try (EmbeddedPostgres pg = EmbeddedPostgres.builder().start()) {
            DataSource ds = pg.getPostgresDatabase();
            System.out.println("Transfer benchmark — 8 threads, 4s mỗi cấu hình");
            for (int accounts : new int[]{10, 10_000}) {
                for (Strategy s : Strategy.values()) {
                    System.out.println("    " + run(ds, s, accounts, 8, 4_000));
                }
            }
        }
    }
}
