package lab.architecture.autoconfig;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Câu hỏi sâu: "Spring Boot quyết định tạo DataSource như thế nào?" — mỗi test là một nhánh quyết định. */
class DataSourceDecisionTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class));

    @Test
    void noUrlButEmbeddedDatabaseOnClasspath_createsEmbeddedH2InHikari() {
        runner.run(ctx -> {
            assertThat(ctx).hasSingleBean(DataSource.class);
            HikariDataSource ds = ctx.getBean(HikariDataSource.class);
            assertThat(ds.getJdbcUrl()).startsWith("jdbc:h2:mem:");
        });
    }

    @Test
    void urlGiven_createsPooledHikariForThatUrl() {
        runner.withPropertyValues("spring.datasource.url=jdbc:h2:mem:orders", "spring.datasource.hikari.maximum-pool-size=7")
                .run(ctx -> {
                    HikariDataSource ds = ctx.getBean(HikariDataSource.class);
                    assertThat(ds.getJdbcUrl()).isEqualTo("jdbc:h2:mem:orders");
                    assertThat(ds.getMaximumPoolSize()).isEqualTo(7);
                });
    }

    @Test
    void noUrlAndNoEmbeddedDatabase_failsWithTheFamousMessage() {
        runner.withClassLoader(new FilteredClassLoader("org.h2", "org.hsqldb", "org.apache.derby"))
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    assertThat(ctx.getStartupFailure()).rootCause().hasMessageContaining("Failed to determine a suitable driver class");
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class MyDataSource {
        @Bean
        DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:mine");
        }
    }

    @Test
    void userDataSourceBean_autoConfigurationBacksOff() {
        runner.withUserConfiguration(MyDataSource.class).run(ctx -> {
            assertThat(ctx).hasSingleBean(DataSource.class);
            assertThat(ctx.getBean(DataSource.class)).isInstanceOf(DriverManagerDataSource.class);
        });
    }
}
