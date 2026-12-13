package lab.architecture.proxies.solutions;

import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.AopContext;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lời giải E6 — ba cách để lời gọi "nội bộ" đi qua proxy.
 * Interceptor ghi tên method mỗi lần bị chặn; mục tiêu: placeOrder() VÀ audit() đều bị chặn.
 */
class SelfInvocationSolutionTest {

    static MethodInterceptor recording(List<String> calls) {
        return inv -> {
            calls.add(inv.getMethod().getName());
            return inv.proceed();
        };
    }

    // ---------- Cách 1 (khuyên dùng): tách method ra bean khác ----------
    static class AuditWriter {
        public void audit(String id) {
        }
    }

    static class OrderServiceSplit {
        private final AuditWriter writer;

        OrderServiceSplit(AuditWriter writer) {
            this.writer = writer;
        }

        public void placeOrder(String id) {
            writer.audit(id);               // gọi sang bean khác → đi qua proxy của AuditWriter
        }
    }

    @Test
    void way1_extractToAnotherBean() {
        List<String> calls = new ArrayList<>();
        AuditWriter writerProxy = proxy(new AuditWriter(), calls, false);
        OrderServiceSplit svc = proxy(new OrderServiceSplit(writerProxy), calls, false);
        svc.placeOrder("A1");
        assertThat(calls).containsExactly("placeOrder", "audit");
    }

    // ---------- Cách 2: tự tiêm chính mình (qua proxy) bằng @Lazy / ObjectProvider ----------
    static class OrderServiceSelf {
        private final ObjectProvider<OrderServiceSelf> self;

        OrderServiceSelf(@Lazy ObjectProvider<OrderServiceSelf> self) {
            this.self = self;
        }

        public void placeOrder(String id) {
            self.getObject().audit(id);     // container trả về PROXY của chính bean này
        }

        public void audit(String id) {
        }
    }

    static final List<String> CTX_CALLS = new ArrayList<>();

    @Configuration(proxyBeanMethods = false)
    static class SelfConfig {
        @Bean
        static org.springframework.beans.factory.config.BeanPostProcessor proxier() {
            return new org.springframework.beans.factory.config.BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String name) {
                    return bean instanceof OrderServiceSelf ? proxy(bean, CTX_CALLS, false) : bean;
                }
            };
        }

        @Bean
        OrderServiceSelf orderService(ObjectProvider<OrderServiceSelf> self) {
            return new OrderServiceSelf(self);
        }
    }

    @Test
    void way2_selfInjection() {
        CTX_CALLS.clear();
        try (var ctx = new AnnotationConfigApplicationContext(SelfConfig.class)) {
            ctx.getBean(OrderServiceSelf.class).placeOrder("A2");
        }
        assertThat(CTX_CALLS).containsExactly("placeOrder", "audit");
    }

    // ---------- Cách 3: AopContext.currentProxy() (cần exposeProxy = true) — gắn code vào Spring AOP ----------
    static class OrderServiceAopContext {
        public void placeOrder(String id) {
            ((OrderServiceAopContext) AopContext.currentProxy()).audit(id);
        }

        public void audit(String id) {
        }
    }

    @Test
    void way3_aopContextCurrentProxy() {
        List<String> calls = new ArrayList<>();
        OrderServiceAopContext svc = proxy(new OrderServiceAopContext(), calls, true);
        svc.placeOrder("A3");
        assertThat(calls).containsExactly("placeOrder", "audit");
    }

    @SuppressWarnings("unchecked")
    static <T> T proxy(Object target, List<String> calls, boolean exposeProxy) {
        ProxyFactory pf = new ProxyFactory(target);
        pf.setProxyTargetClass(true);
        pf.setExposeProxy(exposeProxy);
        pf.addAdvice(recording(calls));
        return (T) pf.getProxy();
    }
}
