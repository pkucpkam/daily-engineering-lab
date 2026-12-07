package lab.database.ssi.solutions;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Random;

/**
 * Lời giải E7 — retry template viết theo cú pháp Java 7 (không lambda, không var, không record)
 * để dán được vào codebase JDBC thuần chạy trên JBoss AS 7.
 * <p>
 * Nguyên tắc:
 * 1. Vòng retry nằm NGOÀI transaction: mỗi lần thử = getConnection → BEGIN → work → COMMIT.
 * 2. Chỉ retry lỗi "transient": 40001 (serialization_failure) và 40P01 (deadlock_detected).
 * 3. Rollback trước khi thử lại (tx đã ở trạng thái aborted, mọi câu sau sẽ báo 25P02).
 * 4. Backoff có jitter + giới hạn số lần → không tạo "retry storm".
 * 5. Callback KHÔNG được có side effect ngoài DB (gửi mail, gọi HTTP) — nó có thể chạy nhiều lần.
 */
public final class LegacyRetryTemplate {

    /** Java 7: interface 1 method, gọi bằng anonymous class. */
    public interface TxCallback<T> {
        T doInTransaction(Connection c) throws SQLException;
    }

    private final DataSource dataSource;
    private final int maxAttempts;
    private final long baseBackoffMs;
    private final Random random = new Random();
    private int lastAttempts;

    public LegacyRetryTemplate(DataSource dataSource, int maxAttempts, long baseBackoffMs) {
        this.dataSource = dataSource;
        this.maxAttempts = maxAttempts;
        this.baseBackoffMs = baseBackoffMs;
    }

    public <T> T execute(int isolation, TxCallback<T> callback) throws SQLException {
        SQLException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            lastAttempts = attempt;
            Connection c = dataSource.getConnection();
            try {
                c.setAutoCommit(false);
                c.setTransactionIsolation(isolation);
                T result = callback.doInTransaction(c);
                c.commit();
                return result;
            } catch (SQLException e) {
                rollbackQuietly(c);
                if (!isTransient(e)) {
                    throw e;
                }
                last = e;
                sleep(attempt);
            } finally {
                closeQuietly(c);
            }
        }
        throw last;
    }

    public int lastAttempts() {
        return lastAttempts;
    }

    static boolean isTransient(SQLException e) {
        // Driver có thể bọc lỗi: duyệt cả chuỗi getNextException / getCause
        Throwable t = e;
        while (t != null) {
            if (t instanceof SQLException) {
                String state = ((SQLException) t).getSQLState();
                if ("40001".equals(state) || "40P01".equals(state)) {
                    return true;
                }
            }
            t = t.getCause();
        }
        return false;
    }

    private void sleep(int attempt) {
        long cap = baseBackoffMs * (1L << Math.min(attempt, 6));
        try {
            Thread.sleep(1 + (long) (random.nextDouble() * cap)); // full jitter
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    private static void rollbackQuietly(Connection c) {
        try {
            c.rollback();
        } catch (SQLException ignored) {
            // bỏ qua: connection sẽ bị close ngay sau đó
        }
    }

    private static void closeQuietly(Connection c) {
        try {
            c.close();
        } catch (SQLException ignored) {
            // bỏ qua
        }
    }
}
