package lab.architecture.autoconfig.app;

import lab.architecture.autoconfig.audit.AuditService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionEvaluationReport;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;

import javax.sql.DataSource;
import java.util.Map;

/**
 * Ứng dụng demo. Nằm ở package lab.architecture.autoconfig.app → component scan KHÔNG quét tới
 * lab.architecture.autoconfig.audit. AuditService vẫn có vì auto-configuration.
 *
 *   mvn -q compile exec:java                                        → in quyết định của các auto-config đáng chú ý
 *   mvn -q compile exec:java -Dexec.args="--debug"                  → thêm CONDITIONS EVALUATION REPORT đầy đủ
 *   mvn -q compile exec:java -Dexec.args="--lab.audit.enabled=false"
 *   mvn -q compile exec:java -Dexec.args="--spring.datasource.url=jdbc:h2:mem:custom"
 */
@SpringBootApplication
public class DemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(DemoApplication.class, args);
    }

    @Bean
    CommandLineRunner explain(ConfigurableApplicationContext ctx) {
        return args -> {
            System.out.println();
            System.out.println("== Bean do auto-configuration tạo");
            ctx.getBeanProvider(AuditService.class).ifAvailable(a -> {
                System.out.println("AuditService   : có, sink = " + a.sink().getClass().getSimpleName());
                a.record("APP_STARTED", Map.of("user", "demo", "password", "s3cret"));
            });
            if (ctx.getBeanProvider(AuditService.class).getIfAvailable() == null) {
                System.out.println("AuditService   : KHÔNG có (lab.audit.enabled=false?)");
            }
            ctx.getBeanProvider(DataSource.class).ifAvailable(ds ->
                    System.out.println("DataSource     : " + ds.getClass().getName() + " → " + describe(ds)));

            System.out.println();
            System.out.println("== Trích condition report (đầy đủ: chạy với --debug)");
            ConditionEvaluationReport report = ConditionEvaluationReport.get(ctx.getBeanFactory());
            report.getConditionAndOutcomesBySource().forEach((source, outcomes) -> {
                if (source.contains("AuditAutoConfiguration") || source.contains("DataSourceAutoConfiguration")
                        || source.contains("DataSourceTransactionManagerAutoConfiguration")) {
                    String verdict = outcomes.isFullMatch() ? "MATCH   " : "NO MATCH";
                    System.out.println(verdict + " " + source.replace("org.springframework.boot.autoconfigure.", "o.s.b.a."));
                    outcomes.forEach(co -> System.out.println("         - " + co.getOutcome().getMessage()));
                }
            });
        };
    }

    private static String describe(DataSource ds) {
        try (var c = ds.getConnection()) {
            return c.getMetaData().getURL();
        } catch (Exception e) {
            return "không kết nối được: " + e.getMessage();
        }
    }
}
