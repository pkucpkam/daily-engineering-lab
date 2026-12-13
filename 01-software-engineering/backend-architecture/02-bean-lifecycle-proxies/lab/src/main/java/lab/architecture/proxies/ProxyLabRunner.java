package lab.architecture.proxies;

import org.springframework.aop.framework.ProxyFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 *   mvn -q compile exec:java                         → JDK dynamic proxy (bean có interface)
 *   mvn -q compile exec:java -Dlab.cglib=true        → CGLIB
 */
public final class ProxyLabRunner {

    public static void main(String[] args) {
        System.out.println("== Vòng đời của lifecycleBean (proxyTargetClass=" + Boolean.getBoolean("lab.cglib") + ")");
        LifecycleLog log;
        try (var ctx = new AnnotationConfigApplicationContext(LabConfig.class)) {
            log = ctx.getBean(LifecycleLog.class);
            Object bean = ctx.getBean("lifecycleBean");
            System.out.println("getBean trả về : " + ProxyKinds.describe(bean));
            System.out.println("instanceof LifecycleBean? " + (bean instanceof LifecycleBean)
                    + " · instanceof Greeter? " + (bean instanceof Greeter));
            System.out.println("greet → " + ((Greeter) bean).greet("An"));
            System.out.println("-- đóng context --");
        }
        log.events().forEach(e -> System.out.println("   " + e));

        System.out.println();
        System.out.println("== CGLIB: self-invocation và method final");
        CallCounter counter = new CallCounter();
        PriceService proxy = cglib(new PriceService("VND"), counter);
        System.out.println("proxy.quote(100)      = " + proxy.quote(100) + "   interceptor chạy: " + counter.intercepted()
                + " lần (quote gọi format nội bộ — format KHÔNG bị chặn)");
        System.out.println("proxy.format(100)     = " + proxy.format(100) + "   interceptor chạy: " + counter.intercepted());
        System.out.println("proxy.finalQuote(100) = " + proxy.finalQuote(100) + "   interceptor chạy: " + counter.intercepted()
                + " (final: không chặn, field null)");
    }

    static PriceService cglib(PriceService target, CallCounter counter) {
        ProxyFactory pf = new ProxyFactory(target);
        pf.setProxyTargetClass(true);
        pf.addAdvice((org.aopalliance.intercept.MethodInterceptor) inv -> {
            counter.hit();
            return inv.proceed();
        });
        return (PriceService) pf.getProxy();
    }
}
