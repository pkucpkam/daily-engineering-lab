package lab.architecture.autoconfig.solutions;

import lab.architecture.autoconfig.audit.AuditAutoConfiguration;
import lab.architecture.autoconfig.audit.AuditService;
import lab.architecture.autoconfig.audit.AuditSink;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Lời giải E7 — thêm FileAuditSink theo đúng quy tắc starter. */
class FileSinkSolutionTest {

    /** Ghi mỗi sự kiện thành một dòng. (Production: buffer + flush định kỳ, xoay file.) */
    static final class FileAuditSink implements AuditSink {
        private final Path file;

        FileAuditSink(Path file) {
            this.file = file;
        }

        @Override
        public synchronized void write(String line) {
            try {
                Files.writeString(file, line + System.lineSeparator(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    /**
     * Auto-config riêng, chạy TRƯỚC AuditAutoConfiguration: khi sink=file, bean FileAuditSink được đăng ký trước
     * → @ConditionalOnMissingBean(AuditSink) của LoggingAuditSink lùi lại. Bean của người dùng vẫn thắng cả hai.
     * (Trong starter thật: thêm dòng vào AutoConfiguration.imports.)
     */
    @AutoConfiguration(before = AuditAutoConfiguration.class)
    @ConditionalOnProperty(prefix = "lab.audit", name = "sink", havingValue = "file")
    static class FileAuditSinkAutoConfiguration {
        @Bean
        @ConditionalOnMissingBean(AuditSink.class)
        FileAuditSink fileAuditSink(Environment env) {
            String file = env.getProperty("lab.audit.file");
            if (file == null || file.isBlank()) {
                // Hỏng sớm, nói rõ phải sửa gì — tốt hơn nhiều so với NPE lúc ghi sự kiện đầu tiên
                throw new IllegalStateException("lab.audit.file là bắt buộc khi lab.audit.sink=file");
            }
            return new FileAuditSink(Path.of(file));
        }
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(FileAuditSinkAutoConfiguration.class, AuditAutoConfiguration.class));

    @Test
    void fileSinkWritesLines(@TempDir Path dir) {
        Path f = dir.resolve("audit.log");
        runner.withPropertyValues("lab.audit.sink=file", "lab.audit.file=" + f, "lab.audit.application=shop")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(AuditSink.class).hasSingleBean(FileAuditSink.class);
                    ctx.getBean(AuditService.class).record("PAY", Map.of("orderId", "42"));
                    assertThat(Files.readAllLines(f)).containsExactly("[shop] PAY orderId=42");
                });
    }

    @Test
    void missingFileFailsFastWithAClearMessage() {
        runner.withPropertyValues("lab.audit.sink=file").run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure()).rootCause().hasMessageContaining("lab.audit.file");
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class UserSink {
        @Bean
        AuditSink mine() {
            return line -> { };
        }
    }

    @Test
    void userSinkStillWins() {
        runner.withUserConfiguration(UserSink.class).withPropertyValues("lab.audit.sink=file")
                .run(ctx -> assertThat(ctx).hasSingleBean(AuditSink.class).hasBean("mine"));
    }
}
