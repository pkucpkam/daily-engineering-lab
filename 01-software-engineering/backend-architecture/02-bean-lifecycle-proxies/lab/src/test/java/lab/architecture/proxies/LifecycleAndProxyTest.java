package lab.architecture.proxies;

import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.AopConfigException;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LifecycleAndProxyTest {

    @Test
    void lifecycleRunsInTheDocumentedOrder() {
        LifecycleLog log;
        try (var ctx = new AnnotationConfigApplicationContext(LabConfig.class)) {
            log = ctx.getBean(LifecycleLog.class);
        }
        assertThat(log.events()).extracting(e -> e.substring(0, e.indexOf('.'))).containsExactly(
                "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "D1", "D2", "D3");
    }

    @Test
    void proxyIsCreatedAfterInitAndReplacesTheBean() {
        try (var ctx = new AnnotationConfigApplicationContext(LabConfig.class)) {
            Object bean = ctx.getBean("lifecycleBean");
            assertThat(AopUtils.isAopProxy(bean)).isTrue();
            // Mặc định của TimingProxyPostProcessor: proxyTargetClass=false + bean có interface → JDK proxy
            assertThat(AopUtils.isJdkDynamicProxy(bean)).isTrue();
            assertThat(bean).isInstanceOf(Greeter.class).isNotInstanceOf(LifecycleBean.class);
            assertThat(((Greeter) bean).greet("An")).isEqualTo("Xin chào, An");
            assertThat(ctx.getBean(CallCounter.class).intercepted()).isEqualTo(1);
        }
    }

    @Test
    void cglibProxyIsASubclass() {
        ProxyFactory pf = new ProxyFactory(new PriceService());
        pf.setProxyTargetClass(true);
        Object proxy = pf.getProxy();
        assertThat(AopUtils.isCglibProxy(proxy)).isTrue();
        assertThat(proxy).isInstanceOf(PriceService.class);
        assertThat(proxy.getClass().getName()).contains("$$SpringCGLIB$$");
    }

    @Test
    void selfInvocationBypassesTheProxy() {
        CallCounter c = new CallCounter();
        PriceService p = ProxyLabRunner.cglib(new PriceService("VND"), c);
        p.quote(100);                                  // quote → this.format: chỉ quote bị chặn
        assertThat(c.intercepted()).isEqualTo(1);
        p.format(100);                                 // gọi từ ngoài → bị chặn
        assertThat(c.intercepted()).isEqualTo(2);
    }

    @Test
    void finalMethodIsNotInterceptedAndSeesTheProxysEmptyFields() {
        CallCounter c = new CallCounter();
        PriceService p = ProxyLabRunner.cglib(new PriceService("VND"), c);
        assertThat(p.finalQuote(100)).isEqualTo("100 null");   // chạy trên object proxy, field chưa khởi tạo
        assertThat(c.intercepted()).isZero();
    }

    static final class FinalService {
        String hi() {
            return "hi";
        }
    }

    @Test
    void finalClassCannotBeSubclassedByCglib() {
        ProxyFactory pf = new ProxyFactory(new FinalService());
        pf.setProxyTargetClass(true);
        assertThatThrownBy(pf::getProxy).isInstanceOf(AopConfigException.class)
                .hasMessageContaining("final");
    }

    @Test
    void handmadeJdkProxyWrapsAnInterface() {
        List<String> timings = new ArrayList<>();
        Greeter real = name -> "Hello " + name;
        Greeter proxied = HandmadeProxy.timing(Greeter.class, real, timings::add);
        assertThat(proxied.greet("An")).isEqualTo("Hello An");
        assertThat(timings).singleElement().asString().startsWith("greet took ");
        assertThat(java.lang.reflect.Proxy.isProxyClass(proxied.getClass())).isTrue();
    }

    // --- scope: prototype tiêm vào singleton ---
    static final AtomicInteger CREATED = new AtomicInteger();

    static class Cart {
        final int id = CREATED.incrementAndGet();
    }

    static class CheckoutService {
        final Cart injectedOnce;
        final ObjectProvider<Cart> carts;

        CheckoutService(Cart injectedOnce, ObjectProvider<Cart> carts) {
            this.injectedOnce = injectedOnce;
            this.carts = carts;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ScopeConfig {
        @Bean
        @Scope("prototype")
        Cart cart() {
            return new Cart();
        }

        @Bean
        CheckoutService checkoutService(Cart cart, ObjectProvider<Cart> carts) {
            return new CheckoutService(cart, carts);
        }
    }

    @Test
    void prototypeInjectedIntoSingletonIsCreatedOnlyOnce() {
        try (var ctx = new AnnotationConfigApplicationContext(ScopeConfig.class)) {
            CheckoutService s = ctx.getBean(CheckoutService.class);
            int first = s.injectedOnce.id;
            assertThat(ctx.getBean(CheckoutService.class).injectedOnce.id).isEqualTo(first);   // vẫn cái cũ
            assertThat(s.carts.getObject().id).isNotEqualTo(s.carts.getObject().id);            // mỗi lần một cái mới
        }
    }
}
