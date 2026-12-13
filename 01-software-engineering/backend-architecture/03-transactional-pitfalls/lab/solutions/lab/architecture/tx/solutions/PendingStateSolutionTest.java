package lab.architecture.tx.solutions;

import lab.architecture.tx.OrderRepository;
import lab.architecture.tx.TxLabRunner;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/** Lời giải E6 — PENDING → gọi đối tác ngoài transaction → PAID/FAILED. */
class PendingStateSolutionTest {

    static final class PendingPaymentService {
        private final OrderRepository repo;
        private final TransactionTemplate tx;
        private final Function<String, String> partner;   // trả "PAID" hoặc ném exception

        PendingPaymentService(OrderRepository repo, TransactionTemplate tx, Function<String, String> partner) {
            this.repo = repo;
            this.tx = tx;
            this.partner = partner;
        }

        void payWithPendingState(String id) {
            tx.executeWithoutResult(s -> repo.insertOrder(id, "PENDING"));      // giữ connection vài ms
            String result;
            try {
                result = partner.apply(id);                                     // KHÔNG giữ connection
            } catch (RuntimeException e) {
                result = "FAILED";                                              // thất bại là một trạng thái, không phải mất đơn
            }
            String finalStatus = result;
            tx.executeWithoutResult(s -> repo.updateStatus(id, finalStatus));
        }
    }

    static String slowOk(String id) {
        LockSupport.parkNanos(300_000_000L);
        return "PAID";
    }

    @Test
    void allEightSucceedWithAPoolOfTwo_andFailuresAreRecorded() throws Exception {
        try (var ctx = TxLabRunner.start()) {
            OrderRepository repo = ctx.getBean(OrderRepository.class);
            TransactionTemplate tx = ctx.getBean(TransactionTemplate.class);
            JdbcTemplate jdbc = ctx.getBean(JdbcTemplate.class);

            var ok = new PendingPaymentService(repo, tx, PendingStateSolutionTest::slowOk);
            try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
                List<Future<?>> fs = new ArrayList<>();
                for (int i = 0; i < 8; i++) {
                    String id = "pend-" + i;
                    fs.add(pool.submit(() -> ok.payWithPendingState(id)));
                }
                for (Future<?> f : fs) f.get();                                 // không exception nào
            }
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE id LIKE 'pend-%' AND status = 'PAID'",
                    Integer.class)).isEqualTo(8);

            var failing = new PendingPaymentService(repo, tx, id -> {
                throw new IllegalStateException("đối tác 503");
            });
            failing.payWithPendingState("fail-1");
            assertThat(jdbc.queryForObject("SELECT status FROM orders WHERE id = 'fail-1'", String.class))
                    .isEqualTo("FAILED");
        }
    }
}
