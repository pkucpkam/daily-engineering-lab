package lab.architecture.proxies.solutions;

import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.locks.LockSupport;

import static org.assertj.core.api.Assertions.assertThat;

/** Lời giải E7 — BPP bọc mọi DataSource, cảnh báo khi getConnection() chờ quá ngưỡng. */
class SlowConnectionSolutionTest {

    static final List<String> WARNINGS = new CopyOnWriteArrayList<>();

    /**
     * Không inject DataSource (hay bất kỳ bean nghiệp vụ nào) vào BPP: mọi dependency của BPP bị tạo SỚM,
     * trước khi các BPP khác (kể cả chính nó và AbstractAutoProxyCreator) sẵn sàng → chúng không được xử lý.
     */
    static class SlowConnectionBeanPostProcessor implements BeanPostProcessor {
        private final long thresholdMs;

        SlowConnectionBeanPostProcessor(long thresholdMs) {
            this.thresholdMs = thresholdMs;
        }

        @Override
        public Object postProcessAfterInitialization(Object bean, String beanName) {
            if (!(bean instanceof DataSource target)) return bean;
            return Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[]{DataSource.class},
                    (proxy, method, args) -> {
                        long t0 = System.nanoTime();
                        try {
                            return method.invoke(target, args);
                        } catch (InvocationTargetException e) {
                            throw e.getCause();
                        } finally {
                            long ms = (System.nanoTime() - t0) / 1_000_000;
                            if (method.getName().equals("getConnection") && ms > thresholdMs) {
                                WARNINGS.add(beanName + ".getConnection() chờ " + ms + "ms");
                            }
                        }
                    });
        }
    }

    /** DataSource giả: getConnection ngủ delayMs rồi trả null (đủ cho test). */
    static DataSource fakeDataSource(long delayMs) {
        return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[]{DataSource.class},
                (p, m, a) -> {
                    if (m.getName().equals("getConnection")) LockSupport.parkNanos(delayMs * 1_000_000);
                    return null;
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class Config {
        @Bean
        static SlowConnectionBeanPostProcessor slowConnectionBpp() {   // static: không kéo Config tạo sớm
            return new SlowConnectionBeanPostProcessor(100);
        }

        @Bean
        DataSource ordersDs() {
            return fakeDataSource(150);
        }

        @Bean
        DataSource reportingDs() {
            return fakeDataSource(5);
        }
    }

    @Test
    void warnsOnlyForTheSlowPool() throws Exception {
        WARNINGS.clear();
        try (var ctx = new AnnotationConfigApplicationContext(Config.class)) {
            DataSource orders = ctx.getBean("ordersDs", DataSource.class);
            DataSource reporting = ctx.getBean("reportingDs", DataSource.class);
            assertThat(AopUtils.isAopProxy(orders)).isFalse();                 // không phải Spring AOP proxy…
            assertThat(Proxy.isProxyClass(orders.getClass())).isTrue();        // …mà là JDK proxy tự tạo
            orders.getConnection();
            reporting.getConnection();
        }
        assertThat(WARNINGS).singleElement().asString().startsWith("ordersDs.getConnection() chờ ");
    }
}
