package lab.architecture.batch;

import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Job thu phí viết tay: thấy rõ chunk, checkpoint và điều gì xảy ra khi chết giữa chừng. */
@Component
public class HandmadeFeeJob {
    static final String JOB_NAME = "fee";

    public enum CheckpointMode {
        /** Checkpoint commit cùng transaction với dữ liệu. */
        SAME_TRANSACTION,
        /** SAI có chủ đích: dữ liệu commit trước, checkpoint ghi sau bằng transaction khác. */
        AFTER_COMMIT
    }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    public HandmadeFeeJob(JdbcTemplate jdbc, TransactionTemplate transaction) {
        this.jdbc = jdbc;
        this.transaction = transaction;
    }

    /**
     * @param crashAfterId giả lập process chết ngay sau khi xử lý id này (dữ liệu của chunk đã commit hay chưa
     *                     phụ thuộc vào mode); 0 nghĩa là không chết
     * @return số transaction đã commit
     */
    public int run(LocalDate businessDate, int chunkSize, CheckpointMode mode, long crashAfterId) {
        int commits = 0;
        long lastId = readCheckpoint();
        while (true) {
            long from = lastId;
            List<Long> ids = jdbc.queryForList(
                    "SELECT id FROM contract WHERE id > ? ORDER BY id LIMIT ?", Long.class, from, chunkSize);
            if (ids.isEmpty()) return commits;
            long to = ids.getLast();

            transaction.executeWithoutResult(status -> {
                for (long id : ids) {
                    insertFee(id, businessDate);
                    if (mode == CheckpointMode.SAME_TRANSACTION && id == crashAfterId) throw new SimulatedCrash(id);
                }
                if (mode == CheckpointMode.SAME_TRANSACTION) saveCheckpoint(to);
            });
            commits++;

            if (mode == CheckpointMode.AFTER_COMMIT) {
                // Khe hở: dữ liệu đã nằm trong DB nhưng job chưa nhớ là đã làm.
                if (crashAfterId > from && crashAfterId <= to) throw new SimulatedCrash(crashAfterId);
                saveCheckpoint(to);
            }
            lastId = to;
        }
    }

    private void insertFee(long contractId, LocalDate businessDate) {
        jdbc.update("INSERT INTO fee(contract_id, business_date, amount) VALUES (?, ?, 1000)", contractId, businessDate);
    }

    private long readCheckpoint() {
        return jdbc.queryForList("SELECT last_id FROM job_checkpoint WHERE job_name = ?", Long.class, JOB_NAME)
                .stream().findFirst().orElse(0L);
    }

    private void saveCheckpoint(long lastId) {
        jdbc.update("MERGE INTO job_checkpoint(job_name, last_id) KEY(job_name) VALUES (?, ?)", JOB_NAME, lastId);
    }

    public static class SimulatedCrash extends RuntimeException {
        SimulatedCrash(long id) {
            super("process chết tại hợp đồng " + id);
        }
    }
}
