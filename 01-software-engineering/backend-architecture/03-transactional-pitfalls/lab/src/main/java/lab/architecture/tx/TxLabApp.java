package lab.architecture.tx;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

/** App tối thiểu: auto-config của Boot (DataSource Hikari + H2, JdbcTemplate, TransactionManager, proxy CGLIB) + bean lab. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import(TxConfig.class)
public class TxLabApp {
}
