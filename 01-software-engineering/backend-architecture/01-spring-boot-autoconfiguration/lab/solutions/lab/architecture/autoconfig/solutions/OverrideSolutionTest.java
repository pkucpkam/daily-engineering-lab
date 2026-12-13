package lab.architecture.autoconfig.solutions;

import com.zaxxer.hikari.HikariDataSource;
import lab.architecture.autoconfig.audit.AuditAutoConfiguration;
import lab.architecture.autoconfig.audit.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lời giải E6 — ba cách "override" auto-configuration, từ nhẹ tới nặng:
 *  1. property            — chỉnh hành vi, giữ bean của Boot (ưu tiên)
 *  2. bean của mình        — thay hẳn bean, vẫn tái dùng DataSourceProperties để không mất binding spring.datasource.*
 *  3. exclude              — tắt cả auto-configuration
 */
class OverrideSolutionTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class, AuditAutoConfiguration.class));

    @Test
    void way1_propertiesOnly() {
        runner.withPropertyValues("spring.datasource.url=jdbc:h2:mem:p", "spring.datasource.hikari.maximum-pool-size=3")
                .run(ctx -> assertThat(ctx.getBean(HikariDataSource.class).getMaximumPoolSize()).isEqualTo(3));
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomHikari {
        // Tái dùng DataSourceProperties do Boot bind sẵn từ spring.datasource.*, chỉ thêm phần tùy biến
        @Bean
        @ConfigurationProperties("app.datasource.hikari")
        HikariDataSource dataSource(DataSourceProperties props) {
            HikariDataSource ds = props.initializeDataSourceBuilder().type(HikariDataSource.class).build();
            ds.setPoolName("orders-pool");
            return ds;
        }
    }

    @Test
    void way2_ownBeanReusingBootProperties() {
        runner.withUserConfiguration(CustomHikari.class)
                .withPropertyValues("spring.datasource.url=jdbc:h2:mem:own", "app.datasource.hikari.maximum-pool-size=5")
                .run(ctx -> {
                    HikariDataSource ds = ctx.getBean(HikariDataSource.class);
                    assertThat(ds.getPoolName()).isEqualTo("orders-pool");
                    assertThat(ds.getJdbcUrl()).isEqualTo("jdbc:h2:mem:own");
                    assertThat(ds.getMaximumPoolSize()).isEqualTo(5);
                });
    }

    // spring.autoconfigure.exclude do AutoConfigurationImportSelector (sau @EnableAutoConfiguration) xử lý.
    // AutoConfigurations.of(...) nạp class trực tiếp nên KHÔNG đọc property này — phải đi qua @EnableAutoConfiguration như app thật.
    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class RealApp {
    }

    @Test
    void way3_excludeTheAutoConfiguration() {
        new ApplicationContextRunner().withUserConfiguration(RealApp.class)
                .run(ctx -> assertThat(ctx).hasSingleBean(AuditService.class));
        new ApplicationContextRunner().withUserConfiguration(RealApp.class)
                .withPropertyValues("spring.autoconfigure.exclude=" + AuditAutoConfiguration.class.getName())
                .run(ctx -> assertThat(ctx).doesNotHaveBean(AuditService.class));
    }
}
