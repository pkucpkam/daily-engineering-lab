package lab.architecture.proxies;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class LabConfig {

    @Bean
    LifecycleLog lifecycleLog() {
        return new LifecycleLog();
    }

    @Bean
    CallCounter callCounter() {
        return new CallCounter();
    }

    // static: BeanPostProcessor phải được tạo rất sớm, trước các bean thường — khai báo static tránh kéo
    // cả LabConfig khởi tạo sớm (Spring cảnh báo "is not eligible for getting processed by all BeanPostProcessors").
    @Bean
    static TimingProxyPostProcessor timingProxyPostProcessor(LifecycleLog log, CallCounter counter) {
        return new TimingProxyPostProcessor(log, counter, Boolean.getBoolean("lab.cglib"));
    }

    @Bean
    GreetingSource greetingSource() {
        return new GreetingSource();
    }

    @Bean(initMethod = "customInit", destroyMethod = "customDestroy")
    LifecycleBean lifecycleBean(LifecycleLog log) {
        return new LifecycleBean(log);
    }
}
