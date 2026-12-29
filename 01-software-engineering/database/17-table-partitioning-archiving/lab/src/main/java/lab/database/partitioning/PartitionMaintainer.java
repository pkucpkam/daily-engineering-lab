package lab.database.partitioning;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/** Tạo sẵn partition tháng tới và gỡ partition quá hạn. Chạy lại bao nhiêu lần cũng cho cùng kết quả. */
public final class PartitionMaintainer {
    private static final String PREFIX = "payment_event_";
    private final Connection connection;

    public PartitionMaintainer(Connection connection) {
        this.connection = connection;
    }

    public static String partitionName(YearMonth month) {
        return PREFIX + "%d_%02d".formatted(month.getYear(), month.getMonthValue());
    }

    public void ensureMonths(YearMonth from, int count) throws SQLException {
        for (int offset = 0; offset < count; offset++) {
            YearMonth month = from.plusMonths(offset);
            // Cận dưới lấy, cận trên bỏ: hai tháng liền nhau không hở và không chồng.
            execute("CREATE TABLE IF NOT EXISTS %s PARTITION OF payment_event FOR VALUES FROM ('%s-01+07') TO ('%s-01+07')"
                    .formatted(partitionName(month), month, month.plusMonths(1)));
        }
    }

    /** Gỡ mọi partition cũ hơn tháng cho trước. Bảng con vẫn còn, để xuất ra kho lưu trữ rồi mới DROP. */
    public List<String> detachBefore(YearMonth oldestToKeep) throws SQLException {
        List<String> expired = attachedPartitions().stream()
                .filter(name -> name.compareTo(partitionName(oldestToKeep)) < 0)
                .toList();
        for (String name : expired) {
            // CONCURRENTLY không chặn đọc ghi bảng cha, nhưng không chạy được trong transaction.
            execute("ALTER TABLE payment_event DETACH PARTITION " + name + " CONCURRENTLY");
        }
        return expired;
    }

    public List<String> attachedPartitions() throws SQLException {
        List<String> names = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("""
                     SELECT inhrelid::regclass::text FROM pg_inherits
                     WHERE inhparent = 'payment_event'::regclass ORDER BY 1""")) {
            while (rows.next()) {
                names.add(rows.getString(1));
            }
        }
        return names;
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
