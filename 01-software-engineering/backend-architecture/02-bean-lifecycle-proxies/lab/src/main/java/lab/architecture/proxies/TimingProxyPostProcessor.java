package lab.architecture.proxies;

import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;

/**
 * Phiên bản thu nhỏ của AbstractAutoProxyCreator (thứ tạo proxy cho @Transactional, @Async, @Cacheable, @Aspect):
 *  - postProcessBeforeInitialization: chỉ ghi log — bean lúc này là object THẬT.
 *  - postProcessAfterInitialization:  nếu class có @Timed → trả về PROXY bọc object thật.
 * Container sẽ lưu và inject object mà BPP trả về → mọi nơi nhận proxy, không phải object gốc.
 */
public class TimingProxyPostProcessor implements BeanPostProcessor {

    private final LifecycleLog log;
    private final CallCounter counter;
    private final boolean proxyTargetClass;

    public TimingProxyPostProcessor(LifecycleLog log, CallCounter counter, boolean proxyTargetClass) {
        this.log = log;
        this.counter = counter;
        this.proxyTargetClass = proxyTargetClass;
    }

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) {
        if (bean.getClass().isAnnotationPresent(Timed.class)) {
            log.add("6. BeanPostProcessor.before (bean là " + bean.getClass().getSimpleName() + ")");
        }
        return bean;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (!bean.getClass().isAnnotationPresent(Timed.class)) {
            return bean;
        }
        ProxyFactory pf = new ProxyFactory(bean);
        pf.setProxyTargetClass(proxyTargetClass);       // false + có interface → JDK proxy; true → CGLIB subclass
        pf.addAdvice((MethodInterceptor) inv -> {
            counter.hit();
            long t0 = System.nanoTime();
            try {
                return inv.proceed();
            } finally {
                long us = (System.nanoTime() - t0) / 1_000;
                if (us > 10_000) log.add("SLOW " + inv.getMethod().getName() + " " + us + "µs");
            }
        });
        Object proxy = pf.getProxy();
        log.add("10. BeanPostProcessor.after → trả về PROXY " + ProxyKinds.describe(proxy));
        return proxy;
    }
}
