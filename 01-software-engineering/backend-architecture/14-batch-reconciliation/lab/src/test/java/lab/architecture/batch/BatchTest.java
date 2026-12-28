package lab.architecture.batch;

import static lab.architecture.batch.HandmadeFeeJob.CheckpointMode.AFTER_COMMIT;
import static lab.architecture.batch.HandmadeFeeJob.CheckpointMode.SAME_TRANSACTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobInstanceAlreadyCompleteException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class BatchTest {
    private static final LocalDate DAY = LocalDate.of(2027, 1, 31);

    @Autowired JdbcTemplate jdbc;
    @Autowired HandmadeFeeJob handmadeJob;
    @Autowired PendingContractReader pendingReader;
    @Autowired Reconciliation reconciliation;
    @Autowired JobLauncher jobLauncher;
    @Autowired Job feeJob;
    @Autowired AtomicLong crashAtId;

    @BeforeEach
    void hundredContracts() {
        jdbc.execute("DELETE FROM fee");
        jdbc.execute("DELETE FROM contract");
        jdbc.execute("DELETE FROM job_checkpoint");
        crashAtId.set(0);
        jdbc.batchUpdate("INSERT INTO contract(id, balance, status) VALUES (?, 500000, 'PENDING')",
                LongStream.rangeClosed(1, 100).mapToObj(id -> new Object[] {id}).toList());
    }

    // --- Viết tay ---

    @Test
    void oneBigTransactionLosesAllWorkWhenItCrashes() {
        assertThatThrownBy(() -> handmadeJob.run(DAY, 100, SAME_TRANSACTION, 95));
        assertThat(feeCount()).isZero();
    }

    @Test
    void chunksKeepFinishedWorkAndRestartContinues() {
        assertThatThrownBy(() -> handmadeJob.run(DAY, 10, SAME_TRANSACTION, 95));
        assertThat(feeCount()).isEqualTo(90);

        int commitsAfterRestart = handmadeJob.run(DAY, 10, SAME_TRANSACTION, 0);

        assertThat(commitsAfterRestart).isEqualTo(1);
        assertThat(reconciliation.check(DAY).isClean()).isTrue();
    }

    @Test
    void checkpointOutsideTheTransactionChargesAChunkTwice() {
        assertThatThrownBy(() -> handmadeJob.run(DAY, 10, AFTER_COMMIT, 45));
        handmadeJob.run(DAY, 10, AFTER_COMMIT, 0);

        assertThat(feeCount()).isEqualTo(110);
        assertThat(reconciliation.check(DAY).duplicated())
                .containsExactly(41L, 42L, 43L, 44L, 45L, 46L, 47L, 48L, 49L, 50L);
    }

    // --- Lật trang trên tập đang co lại ---

    @Test
    void offsetPagingSkipsHalfOfAShrinkingSet() {
        assertThat(pendingReader.processWithOffset(10)).isEqualTo(50);
    }

    @Test
    void keysetPagingVisitsEveryRow() {
        assertThat(pendingReader.processWithKeyset(10)).isEqualTo(100);
    }

    // --- Spring Batch ---

    @Test
    void springBatchRestartsFromTheFailedChunk() throws Exception {
        JobParameters parameters = parameters(DAY);
        crashAtId.set(57);
        JobExecution failed = jobLauncher.run(feeJob, parameters);
        assertThat(failed.getStatus()).isEqualTo(BatchStatus.FAILED);
        assertThat(feeCount()).isEqualTo(50);

        crashAtId.set(0);
        JobExecution restarted = jobLauncher.run(feeJob, parameters);

        assertThat(restarted.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(step(restarted).getReadCount()).isEqualTo(50);
        assertThat(reconciliation.check(DAY).isClean()).isTrue();
    }

    @Test
    void sameParametersCannotRunTwiceAfterSuccess() throws Exception {
        JobParameters parameters = parameters(DAY.plusDays(1));
        jobLauncher.run(feeJob, parameters);
        assertThatThrownBy(() -> jobLauncher.run(feeJob, parameters))
                .isInstanceOf(JobInstanceAlreadyCompleteException.class);
        assertThat(feeCount()).isEqualTo(100);
    }

    @Test
    void addingATimestampParameterDefeatsThatProtection() throws Exception {
        LocalDate day = DAY.plusDays(2);
        for (long run = 1; run <= 2; run++) {
            jobLauncher.run(feeJob, new JobParametersBuilder(parameters(day)).addLong("run", run).toJobParameters());
        }
        assertThat(feeCount()).isEqualTo(200);
        assertThat(reconciliation.check(day).duplicated()).hasSize(100);
    }

    @Test
    void completedJobMayStillHaveSkippedRows() throws Exception {
        LocalDate day = DAY.plusDays(3);
        jdbc.update("UPDATE contract SET balance = -1 WHERE id IN (13, 14, 77)");

        JobExecution execution = jobLauncher.run(feeJob, parameters(day));

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(step(execution).getSkipCount()).isEqualTo(3);
        assertThat(reconciliation.check(day).missing()).isEqualTo(List.of(13L, 14L, 77L));
    }

    @Test
    void tooManyBadRowsFailTheJob() throws Exception {
        jdbc.update("UPDATE contract SET balance = -1 WHERE id BETWEEN 21 AND 26");
        assertThat(jobLauncher.run(feeJob, parameters(DAY.plusDays(4))).getStatus()).isEqualTo(BatchStatus.FAILED);
    }

    private static JobParameters parameters(LocalDate businessDate) {
        return new JobParametersBuilder().addLocalDate("businessDate", businessDate).toJobParameters();
    }

    private static StepExecution step(JobExecution execution) {
        return execution.getStepExecutions().iterator().next();
    }

    private int feeCount() {
        return jdbc.queryForObject("SELECT count(*) FROM fee", Integer.class);
    }
}
