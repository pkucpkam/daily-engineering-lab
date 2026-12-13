package lab.architecture.autoconfig;

import lab.architecture.autoconfig.audit.AuditAutoConfiguration;
import lab.architecture.autoconfig.audit.AuditService;
import lab.architecture.autoconfig.audit.AuditSink;
import lab.architecture.autoconfig.audit.InMemoryAuditSink;
import lab.architecture.autoconfig.audit.LoggingAuditSink;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.condition.ConditionEvaluationReport;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ApplicationContextRunner dựng một ApplicationContext nhỏ cho mỗi kịch bản (vài chục ms),
 * không cần @SpringBootTest. Đây là cách chính Spring Boot test các auto-configuration của nó.
 */
class AuditAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AuditAutoConfiguration.class));

    @Test
    void defaultsToLoggingSink() {
        runner.run(ctx -> {
            assertThat(ctx).hasSingleBean(AuditService.class);
            assertThat(ctx).hasSingleBean(AuditSink.class);
            assertThat(ctx.getBean(AuditSink.class)).isInstanceOf(LoggingAuditSink.class);
        });
    }

    @Test
    void propertyTurnsTheWholeAutoConfigurationOff() {
        runner.withPropertyValues("lab.audit.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(AuditService.class).doesNotHaveBean(AuditSink.class));
    }

    @Test
    void propertySelectsTheMemorySinkAndMasksFields() {
        runner.withPropertyValues("lab.audit.sink=memory", "lab.audit.application=shop", "lab.audit.mask-fields=password")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(AuditSink.class);
                    InMemoryAuditSink sink = ctx.getBean(InMemoryAuditSink.class);
                    ctx.getBean(AuditService.class).record("LOGIN", Map.of("user", "an", "password", "123"));
                    assertThat(sink.lines()).containsExactly("[shop] LOGIN password=*** user=an");
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class UserSinkConfig {
        @Bean
        AuditSink mySink() {
            return line -> { };
        }
    }

    @Test
    void userDefinedBeanMakesAutoConfigurationBackOff() {
        runner.withUserConfiguration(UserSinkConfig.class).run(ctx -> {
            assertThat(ctx).hasSingleBean(AuditSink.class);
            assertThat(ctx).hasBean("mySink").doesNotHaveBean(LoggingAuditSink.class);
            assertThat(ctx.getBean(AuditService.class).sink()).isSameAs(ctx.getBean("mySink"));
        });
    }

    @Test
    void missingClassOnClasspathSkipsEverything() {
        // Giả lập "thư viện audit không có trên classpath"
        runner.withClassLoader(new FilteredClassLoader(AuditService.class))
                .run(ctx -> assertThat(ctx).doesNotHaveBean(AuditSink.class));
    }

    @Test
    void conditionReportExplainsTheDecision() {
        runner.withPropertyValues("lab.audit.enabled=false").run(ctx -> {
            var outcomes = ConditionEvaluationReport.get(ctx.getBeanFactory())
                    .getConditionAndOutcomesBySource().get(AuditAutoConfiguration.class.getName());
            assertThat(outcomes.isFullMatch()).isFalse();
            String messages = outcomes.stream().map(co -> co.getOutcome().getMessage())
                    .reduce("", (a, b) -> a + "\n" + b);
            System.out.println("Condition report cho AuditAutoConfiguration:" + messages);
            assertThat(messages).contains("lab.audit.enabled");
        });
    }
}
