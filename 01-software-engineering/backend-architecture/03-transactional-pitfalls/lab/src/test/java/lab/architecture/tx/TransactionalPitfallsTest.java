package lab.architecture.tx;

import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.transaction.UnexpectedRollbackException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Mỗi test chứng minh một cạm bẫy. Context là app Boot thật (auto-config đầy đủ), H2 in-memory. */
class TransactionalPitfallsTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TxLabApp.class)
            .withPropertyValues("spring.datasource.url=jdbc:h2:mem:pitfalls-${random.uuid}");

    @Test
    void beansWithTransactionalAreCglibProxies() {
        runner.run(ctx -> {
            assertThat(AopUtils.isCglibProxy(ctx.getBean(OrderService.class))).isTrue();
            assertThat(AopUtils.isAopProxy(ctx.getBean(OrderRepository.class))).isFalse();   // không có @Transactional
        });
    }

    @Test
    void pitfall1_selfInvocationHasNoTransaction() {
        runner.run(ctx -> {
            OrderService svc = ctx.getBean(OrderService.class);
            OrderRepository repo = ctx.getBean(OrderRepository.class);

            assertThatThrownBy(() -> svc.saveThenFail("viaProxy")).isInstanceOf(IllegalStateException.class);
            assertThat(repo.countOrders("viaProxy")).isZero();          // qua proxy → rollback

            assertThatThrownBy(() -> svc.placeOrderViaThis("viaThis")).isInstanceOf(IllegalStateException.class);
            assertThat(repo.countOrders("viaThis")).isOne();            // ❌ không transaction → insert đã auto-commit
        });
    }

    @Test
    void pitfall2_checkedExceptionCommitsByDefault() {
        runner.run(ctx -> {
            OrderService svc = ctx.getBean(OrderService.class);
            OrderRepository repo = ctx.getBean(OrderRepository.class);

            assertThatThrownBy(() -> svc.saveThenDeclined("checked")).isInstanceOf(PaymentDeclinedException.class);
            assertThat(repo.countOrders("checked")).isOne();            // ❌ COMMIT dù có exception

            assertThatThrownBy(() -> svc.saveThenDeclinedRollback("rbf")).isInstanceOf(PaymentDeclinedException.class);
            assertThat(repo.countOrders("rbf")).isZero();               // ✅ rollbackFor = Exception.class
        });
    }

    @Test
    void pitfall3a_requiresNewSurvivesOuterRollback() {
        runner.run(ctx -> {
            CheckoutService svc = ctx.getBean(CheckoutService.class);
            OrderRepository repo = ctx.getBean(OrderRepository.class);

            assertThatThrownBy(() -> svc.checkoutAndFail("c1")).isInstanceOf(IllegalStateException.class);
            assertThat(repo.countOrders("c1")).isZero();
            assertThat(repo.countAudit("c1 required")).isZero();        // REQUIRED: cùng số phận với transaction ngoài
            assertThat(repo.countAudit("c1 requires_new")).isOne();     // REQUIRES_NEW: đã commit riêng
        });
    }

    @Test
    void pitfall3b_catchingInnerRequiredFailureStillRollsBackEverything() {
        runner.run(ctx -> {
            CheckoutService svc = ctx.getBean(CheckoutService.class);
            OrderRepository repo = ctx.getBean(OrderRepository.class);

            assertThatThrownBy(() -> svc.checkoutSwallowingInnerFailure("c2"))
                    .isInstanceOf(UnexpectedRollbackException.class)
                    .hasMessageContaining("rollback-only");
            assertThat(repo.countOrders("c2")).isZero();                 // order cũng mất, dù lỗi đã bị "nuốt"
        });
    }

    @Test
    void pitfall4_readOnlyIsAHintNotAGuard() {
        runner.run(ctx -> {
            ReportService svc = ctx.getBean(ReportService.class);
            OrderRepository repo = ctx.getBean(OrderRepository.class);
            assertThat(svc.isReadOnlyFlagSet()).isTrue();
            // H2 bỏ qua Connection.setReadOnly(true) → ghi vẫn thành công. PostgreSQL thì sẽ báo
            // "cannot execute INSERT in a read-only transaction" (driver gửi SET TRANSACTION READ ONLY).
            svc.writeInsideReadOnly("ro");
            assertThat(repo.countOrders("ro")).isOne();
        });
    }
}
