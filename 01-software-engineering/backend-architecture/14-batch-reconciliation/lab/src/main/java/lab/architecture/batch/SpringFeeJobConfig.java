package lab.architecture.batch;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.batch.item.database.JdbcBatchItemWriter;
import org.springframework.batch.item.database.JdbcPagingItemReader;
import org.springframework.batch.item.database.Order;
import org.springframework.batch.item.database.builder.JdbcBatchItemWriterBuilder;
import org.springframework.batch.item.database.builder.JdbcPagingItemReaderBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/** Cùng bài toán, để Spring Batch giữ checkpoint, đếm và cho chạy tiếp. */
@Configuration
public class SpringFeeJobConfig {
    static final int CHUNK_SIZE = 10;

    public record Contract(long id, long balance) {}

    public record Fee(long contractId, LocalDate businessDate, long amount) {}

    /** Số dư âm là dữ liệu hỏng của riêng một hợp đồng: bỏ qua và ghi lại, không làm chết cả job. */
    public static class BadContractException extends RuntimeException {
        BadContractException(long id) {
            super("số dư âm ở hợp đồng " + id);
        }
    }

    /** Công tắc cho test: id sẽ gây lỗi hạ tầng (không được phép skip). 0 là không lỗi. */
    @Bean
    AtomicLong crashAtId() {
        return new AtomicLong();
    }

    @Bean
    Job feeJob(JobRepository jobRepository, Step feeStep) {
        return new JobBuilder("feeJob", jobRepository).start(feeStep).build();
    }

    @Bean
    Step feeStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                 JdbcPagingItemReader<Contract> contractReader, ItemProcessor<Contract, Fee> feeProcessor,
                 JdbcBatchItemWriter<Fee> feeWriter) {
        return new StepBuilder("feeStep", jobRepository)
                .<Contract, Fee>chunk(CHUNK_SIZE, transactionManager)
                .reader(contractReader)
                .processor(feeProcessor)
                .writer(feeWriter)
                .faultTolerant()
                .skip(BadContractException.class)
                // Quá ngưỡng này thì không còn là vài dòng hỏng nữa mà là cả file hoặc cả nguồn hỏng.
                .skipLimit(5)
                .build();
    }

    @Bean
    JdbcPagingItemReader<Contract> contractReader(DataSource dataSource) {
        return new JdbcPagingItemReaderBuilder<Contract>()
                .name("contractReader")
                .dataSource(dataSource)
                .selectClause("SELECT id, balance")
                .fromClause("FROM contract")
                .sortKeys(java.util.Map.of("id", Order.ASCENDING))
                .pageSize(CHUNK_SIZE)
                .rowMapper((resultSet, row) -> new Contract(resultSet.getLong("id"), resultSet.getLong("balance")))
                .build();
    }

    @Bean
    @StepScope
    ItemProcessor<Contract, Fee> feeProcessor(
            @Value("#{jobParameters['businessDate']}") LocalDate businessDate, AtomicLong crashAtId) {
        return contract -> {
            if (contract.id() == crashAtId.get()) throw new IllegalStateException("mất kết nối tại " + contract.id());
            if (contract.balance() < 0) throw new BadContractException(contract.id());
            return new Fee(contract.id(), businessDate, 1_000);
        };
    }

    @Bean
    JdbcBatchItemWriter<Fee> feeWriter(DataSource dataSource) {
        return new JdbcBatchItemWriterBuilder<Fee>()
                .dataSource(dataSource)
                .sql("INSERT INTO fee(contract_id, business_date, amount) VALUES (?, ?, ?)")
                .itemPreparedStatementSetter((fee, statement) -> {
                    statement.setLong(1, fee.contractId());
                    statement.setObject(2, fee.businessDate());
                    statement.setLong(3, fee.amount());
                })
                .build();
    }
}
