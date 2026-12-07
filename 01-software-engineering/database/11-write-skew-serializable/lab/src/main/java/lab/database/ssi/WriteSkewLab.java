package lab.database.ssi;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bài toán "bác sĩ trực" (doctors on call) — ví dụ kinh điển của write skew.
 * <p>
 * Invariant nghiệp vụ: mỗi ca (shift) phải luôn có ít nhất 1 bác sĩ đang trực.
 * Mỗi bác sĩ muốn xin nghỉ sẽ: đếm số người đang trực của ca → nếu ≥ 2 thì tự tắt on_duty của mình.
 * Hai transaction đọc cùng một tập dòng nhưng GHI hai dòng khác nhau → write skew.
 */
public final class WriteSkewLab {

    public static final String SERIALIZATION_FAILURE = "40001";

    private WriteSkewLab() {
    }

    /** Kết quả của một kịch bản 2 transaction. state = "OK" hoặc SQLSTATE của lỗi. */
    public record Outcome(int onDutyLeft, String tx1State, String tx2State) {
    }

    public record RetryOutcome(int onDutyLeft, int wentOff, int refused, int retries) {
    }

    public record BenchResult(String mode, int threads, int shifts, int ops, long elapsedMs,
                              int retries, int violations) {
        public double opsPerSec() {
            return ops * 1000.0 / Math.max(1, elapsedMs);
        }

        @Override
        public String toString() {
            return String.format("%-26s threads=%d shifts=%-4d ops=%d time=%dms (%.0f ops/s) retries=%d violations=%d",
                    mode, threads, shifts, ops, elapsedMs, opsPerSec(), retries, violations);
        }
    }

    // ------------------------------------------------------------------ setup

    /**
     * Tạo bảng on_call với {@code shifts} ca, mỗi ca 2 bác sĩ (alice, bob) đều đang trực.
     *
     * @param withIndex có tạo index trên shift_id không — ảnh hưởng trực tiếp tới độ mịn của SIRead lock.
     */
    public static void setup(DataSource ds, int shifts, boolean withIndex) throws SQLException {
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("DROP TABLE IF EXISTS on_call");
            st.execute("""
                    CREATE TABLE on_call (
                        id       SERIAL PRIMARY KEY,
                        shift_id INT     NOT NULL,
                        doctor   TEXT    NOT NULL,
                        on_duty  BOOLEAN NOT NULL
                    )""");
            st.execute("INSERT INTO on_call (shift_id, doctor, on_duty) "
                    + "SELECT s, d, true FROM generate_series(1," + shifts + ") s, "
                    + "unnest(ARRAY['alice','bob']) d ORDER BY s, d");
            if (withIndex) {
                st.execute("CREATE INDEX on_call_shift_idx ON on_call (shift_id)");
            }
            st.execute("ANALYZE on_call");
        }
    }

    public static int onDuty(DataSource ds, int shiftId) throws SQLException {
        try (Connection c = ds.getConnection()) {
            return countOnDuty(c, shiftId);
        }
    }

    static int countOnDuty(Connection c, int shiftId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT count(*) FROM on_call WHERE shift_id = ? AND on_duty")) {
            ps.setInt(1, shiftId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    static int goOff(Connection c, int shiftId, String doctor) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE on_call SET on_duty = false WHERE shift_id = ? AND doctor = ?")) {
            ps.setInt(1, shiftId);
            ps.setString(2, doctor);
            return ps.executeUpdate();
        }
    }

    static Connection begin(DataSource ds, int isolation) throws SQLException {
        Connection c = ds.getConnection();
        c.setAutoCommit(false);
        c.setTransactionIsolation(isolation);
        return c;
    }

    // ------------------------------------------------------ deterministic 2-tx

    /**
     * Interleaving cố định trên 2 connection (không cần thread vì 2 tx ghi 2 dòng khác nhau → không chờ lock):
     * <pre>
     * T1: BEGIN; count(shiftA)            T2: BEGIN; count(shiftB)
     * T1: UPDATE alice OFF (shiftA)       T2: UPDATE bob OFF (shiftB)
     * T1: COMMIT                          T2: COMMIT
     * </pre>
     * Khi shiftA == shiftB → write skew thật. Khi khác nhau → hai tx KHÔNG xung đột về logic,
     * dùng để đo false positive của SSI.
     */
    public static Outcome twoDoctors(DataSource ds, int isolation, int shiftA, int shiftB) throws SQLException {
        Step t1 = new Step();
        Step t2 = new Step();
        try (Connection c1 = begin(ds, isolation); Connection c2 = begin(ds, isolation)) {
            int seen1 = t1.run(() -> countOnDuty(c1, shiftA), -1);
            int seen2 = t2.run(() -> countOnDuty(c2, shiftB), -1);
            if (seen1 >= 2) {
                t1.run(() -> goOff(c1, shiftA, "alice"), 0);
            }
            if (seen2 >= 2) {
                t2.run(() -> goOff(c2, shiftB, "bob"), 0);
            }
            t1.finish(c1);
            t2.finish(c2);
        }
        return new Outcome(onDuty(ds, shiftA), t1.state, t2.state);
    }

    /** READ COMMITTED + khóa TẤT CẢ dòng của ca bằng FOR UPDATE trước khi đếm → T2 phải chờ T1. */
    public static Outcome twoDoctorsForUpdate(DataSource ds, int shiftId) throws Exception {
        CountDownLatch t1Locked = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> f1 = pool.submit(() -> {
                try (Connection c = begin(ds, Connection.TRANSACTION_READ_COMMITTED)) {
                    int seen = countWithRowLocks(c, shiftId);
                    t1Locked.countDown();
                    Thread.sleep(200); // giữ lock đủ lâu để T2 chắc chắn phải xếp hàng chờ
                    if (seen >= 2) {
                        goOff(c, shiftId, "alice");
                    }
                    c.commit();
                    return "OK";
                }
            });
            Future<String> f2 = pool.submit(() -> {
                t1Locked.await();
                try (Connection c = begin(ds, Connection.TRANSACTION_READ_COMMITTED)) {
                    int seen = countWithRowLocks(c, shiftId); // block tới khi T1 commit, rồi thấy bản mới
                    if (seen >= 2) {
                        goOff(c, shiftId, "bob");
                    }
                    c.commit();
                    return seen >= 2 ? "OK" : "REFUSED(seen=" + seen + ")";
                }
            });
            String s1 = f1.get(10, TimeUnit.SECONDS);
            String s2 = f2.get(10, TimeUnit.SECONDS);
            return new Outcome(onDuty(ds, shiftId), s1, s2);
        } finally {
            pool.shutdownNow();
        }
    }

    /** Không dùng được count(*) ... FOR UPDATE (aggregate) → lấy dòng ra và đếm ở Java. */
    static int countWithRowLocks(Connection c, int shiftId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT on_duty FROM on_call WHERE shift_id = ? ORDER BY id FOR UPDATE")) {
            ps.setInt(1, shiftId);
            int n = 0;
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (rs.getBoolean(1)) {
                        n++;
                    }
                }
            }
            return n;
        }
    }

    // ------------------------------------------------------------- retry loop

    @FunctionalInterface
    public interface TxWork<T> {
        T apply(Connection c) throws SQLException;
    }

    /**
     * Vòng retry đúng chuẩn: nằm NGOÀI transaction, mỗi lần thử là 1 transaction mới hoàn toàn,
     * chỉ retry SQLSTATE 40001 (và 40P01 deadlock), có backoff + jitter, có giới hạn số lần.
     */
    public static <T> T inSerializableTx(DataSource ds, TxWork<T> work, int maxAttempts, AtomicInteger retries)
            throws SQLException {
        try (Connection c = ds.getConnection()) {
            return inTx(c, Connection.TRANSACTION_SERIALIZABLE, work, maxAttempts, retries, true);
        }
    }

    /** Cùng vòng retry nhưng tái sử dụng 1 connection (giống lấy từ pool) — mỗi vòng là 1 transaction mới. */
    public static <T> T inTx(Connection c, int isolation, TxWork<T> work, int maxAttempts,
                             AtomicInteger retries, boolean backoff) throws SQLException {
        c.setAutoCommit(false);
        c.setTransactionIsolation(isolation);
        for (int attempt = 1; ; attempt++) {
            try {
                T result = work.apply(c);
                c.commit(); // lỗi 40001 có thể nổ ngay ở COMMIT — phải nằm trong try
                return result;
            } catch (SQLException e) {
                safeRollback(c); // bắt buộc: tx đã ở trạng thái aborted (25P02)
                boolean retryable = SERIALIZATION_FAILURE.equals(e.getSQLState())
                        || "40P01".equals(e.getSQLState());
                if (!retryable || attempt >= maxAttempts) {
                    throw e;
                }
                retries.incrementAndGet();
                if (backoff) {
                    sleepBackoff(attempt);
                }
            }
        }
    }

    private static void sleepBackoff(int attempt) {
        long cap = Math.min(50, 2L << attempt); // 4, 8, 16, 32, 50 ms
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(1, cap + 1)); // full jitter
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    /** Hai thread cùng xin nghỉ trong 1 ca dưới SERIALIZABLE + retry. Invariant phải giữ: còn đúng 1 người. */
    public static RetryOutcome concurrentWithRetry(DataSource ds, int shiftId) throws Exception {
        AtomicInteger retries = new AtomicInteger();
        AtomicInteger wentOff = new AtomicInteger();
        AtomicInteger refused = new AtomicInteger();
        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?>[] fs = new Future<?>[2];
            String[] doctors = {"alice", "bob"};
            for (int i = 0; i < 2; i++) {
                String doctor = doctors[i];
                fs[i] = pool.submit(() -> {
                    barrier.await();
                    boolean off = inSerializableTx(ds, c -> {
                        int seen = countOnDuty(c, shiftId);
                        sleepQuietly(50); // mở rộng cửa sổ chồng lấn → gần như chắc chắn xung đột
                        if (seen >= 2) {
                            goOff(c, shiftId, doctor);
                            return true;
                        }
                        return false;
                    }, 5, retries);
                    (off ? wentOff : refused).incrementAndGet();
                    return null;
                });
            }
            for (Future<?> f : fs) {
                f.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        return new RetryOutcome(onDuty(ds, shiftId), wentOff.get(), refused.get(), retries.get());
    }

    // ------------------------------------------------------------ SIRead locks

    /**
     * Mở 1 transaction SERIALIZABLE, đọc 1 ca, rồi nhìn từ connection khác xem nó đang giữ những
     * SIRead lock nào (locktype = relation / page / tuple). Đây là "dấu vết đọc" mà SSI dùng để
     * phát hiện rw-dependency — KHÔNG chặn ai cả.
     */
    public static Map<String, Integer> siReadLocksAfterRead(DataSource ds, int shiftId) throws SQLException {
        Map<String, Integer> result = new LinkedHashMap<>();
        try (Connection tx = begin(ds, Connection.TRANSACTION_SERIALIZABLE);
             Connection observer = ds.getConnection()) {
            int pid = backendPid(tx);
            countOnDuty(tx, shiftId);
            try (PreparedStatement ps = observer.prepareStatement("""
                    SELECT locktype || ':' || coalesce(relation::regclass::text, '-') AS k, count(*)
                    FROM pg_locks
                    WHERE pid = ? AND mode = 'SIReadLock'
                    GROUP BY 1 ORDER BY 1""")) {
                ps.setInt(1, pid);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.put(rs.getString(1), rs.getInt(2));
                    }
                }
            }
            tx.rollback();
        }
        return result;
    }

    public static String plan(DataSource ds, int shiftId) throws SQLException {
        try (Connection c = ds.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "EXPLAIN (COSTS OFF) SELECT count(*) FROM on_call WHERE shift_id = " + shiftId + " AND on_duty");
             ResultSet rs = ps.executeQuery()) {
            StringBuilder sb = new StringBuilder();
            while (rs.next()) {
                sb.append(rs.getString(1).strip()).append(" | ");
            }
            return sb.toString();
        }
    }

    // --------------------------------------------------------------- workload

    public enum Mode { REPEATABLE_READ_UNSAFE, SERIALIZABLE_RETRY, READ_COMMITTED_FOR_UPDATE }

    /**
     * Mỗi op: chọn ngẫu nhiên (shift, doctor). Nếu bác sĩ đang trực → xin nghỉ khi ca có ≥ 2 người;
     * nếu đang nghỉ → quay lại trực. Sau mỗi lần "xin nghỉ" thành công, kiểm tra lại bằng tx mới:
     * nếu ca còn 0 người → invariant đã bị phá (violation).
     */
    public static BenchResult workload(DataSource ds, Mode mode, int threads, int shifts, int opsPerThread)
            throws Exception {
        setup(ds, shifts, true);
        AtomicInteger retries = new AtomicInteger();
        AtomicInteger violations = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CyclicBarrier start = new CyclicBarrier(threads + 1);
        try {
            Future<?>[] fs = new Future<?>[threads];
            for (int t = 0; t < threads; t++) {
                fs[t] = pool.submit(() -> {
                    // mỗi worker giữ 1 connection suốt bài đo (giống pool) — mở connection mới mỗi op
                    // trên Windows tốn ~50–100ms vì PG fork/spawn 1 process, sẽ che mất chi phí thật của SSI
                    try (Connection worker = ds.getConnection(); Connection checker = ds.getConnection()) {
                        start.await();
                        for (int i = 0; i < opsPerThread; i++) {
                            int shift = ThreadLocalRandom.current().nextInt(1, shifts + 1);
                            String doctor = ThreadLocalRandom.current().nextBoolean() ? "alice" : "bob";
                            boolean wentOff = oneOp(worker, mode, shift, doctor, retries);
                            if (wentOff && countOnDuty(checker, shift) == 0) {
                                violations.incrementAndGet();
                            }
                        }
                    }
                    return null;
                });
            }
            start.await();
            long t0 = System.nanoTime();
            for (Future<?> f : fs) {
                f.get(120, TimeUnit.SECONDS);
            }
            long ms = (System.nanoTime() - t0) / 1_000_000;
            return new BenchResult(mode.name(), threads, shifts, threads * opsPerThread, ms,
                    retries.get(), violations.get());
        } finally {
            pool.shutdownNow();
        }
    }

    private static boolean oneOp(Connection conn, Mode mode, int shift, String doctor, AtomicInteger retries)
            throws SQLException {
        TxWork<Boolean> logic = c -> {
            int seen = mode == Mode.READ_COMMITTED_FOR_UPDATE ? countWithRowLocks(c, shift) : countOnDuty(c, shift);
            boolean meOn;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT on_duty FROM on_call WHERE shift_id = ? AND doctor = ?")) {
                ps.setInt(1, shift);
                ps.setString(2, doctor);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    meOn = rs.getBoolean(1);
                }
            }
            if (meOn && seen >= 2) {
                goOff(c, shift, doctor);
                return true;
            }
            if (!meOn) {
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE on_call SET on_duty = true WHERE shift_id = ? AND doctor = ?")) {
                    ps.setInt(1, shift);
                    ps.setString(2, doctor);
                    ps.executeUpdate();
                }
            }
            return false;
        };
        return switch (mode) {
            case SERIALIZABLE_RETRY -> inTx(conn, Connection.TRANSACTION_SERIALIZABLE, logic, 20, retries, true);
            case READ_COMMITTED_FOR_UPDATE -> inTx(conn, Connection.TRANSACTION_READ_COMMITTED, logic, 20, retries, false);
            // RR vẫn có thể ném 40001 khi 2 tx sửa CÙNG 1 dòng (first-committer-wins) → cũng cần retry
            case REPEATABLE_READ_UNSAFE -> inTx(conn, Connection.TRANSACTION_REPEATABLE_READ, logic, 20, retries, true);
        };
    }

    // ---------------------------------------------------------------- helpers

    static int backendPid(Connection c) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT pg_backend_pid()")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    static void safeRollback(Connection c) {
        try {
            c.rollback();
        } catch (SQLException ignored) {
            // connection có thể đã hỏng; close() sẽ dọn
        }
    }

    static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @FunctionalInterface
    interface SqlCall {
        int call() throws SQLException;
    }

    /** Theo dõi trạng thái 1 transaction: lần lỗi đầu tiên → transaction coi như hỏng, bỏ qua bước sau. */
    static final class Step {
        String state = "OK";
        static volatile String lastError = "";

        int run(SqlCall call, int fallback) {
            if (!"OK".equals(state)) {
                return fallback;
            }
            try {
                return call.call();
            } catch (SQLException e) {
                state = e.getSQLState();
                lastError = e.getMessage();
                return fallback;
            }
        }

        void finish(Connection c) {
            if ("OK".equals(state)) {
                try {
                    c.commit();
                } catch (SQLException e) {
                    state = e.getSQLState();
                    lastError = e.getMessage();
                }
            } else {
                safeRollback(c);
            }
        }
    }
}
