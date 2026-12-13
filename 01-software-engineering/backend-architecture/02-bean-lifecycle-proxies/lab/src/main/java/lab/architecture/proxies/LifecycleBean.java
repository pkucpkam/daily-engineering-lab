package lab.architecture.proxies;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.BeanNameAware;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;

/**
 * Bean "khai báo đủ mọi hook" để thấy thứ tự vòng đời. Được đăng ký bằng
 * @Bean(initMethod = "customInit", destroyMethod = "customDestroy") trong LabConfig.
 * @Timed → TimingProxyPostProcessor sẽ bọc nó trong proxy ở bước cuối.
 */
@Timed
public class LifecycleBean implements Greeter, BeanNameAware, BeanFactoryAware, ApplicationContextAware,
        InitializingBean, DisposableBean {

    private final LifecycleLog log;
    private String greeting;

    public LifecycleBean(LifecycleLog log) {
        this.log = log;
        log.add("1. constructor (instantiate)");
    }

    @Autowired
    public void setGreeting(GreetingSource source) {
        this.greeting = source.word();
        log.add("2. @Autowired setter (populate properties)");
    }

    @Override
    public void setBeanName(String name) {
        log.add("3. BeanNameAware.setBeanName(" + name + ")");
    }

    @Override
    public void setBeanFactory(BeanFactory beanFactory) {
        log.add("4. BeanFactoryAware.setBeanFactory");
    }

    @Override
    public void setApplicationContext(ApplicationContext ctx) {
        // ApplicationContextAware được gọi bởi một BeanPostProcessor nội bộ (ApplicationContextAwareProcessor)
        log.add("5. ApplicationContextAware.setApplicationContext");
    }

    @PostConstruct
    void postConstruct() {
        // @PostConstruct cũng do một BeanPostProcessor (CommonAnnotationBeanPostProcessor) gọi, trong "before init"
        log.add("7. @PostConstruct");
    }

    @Override
    public void afterPropertiesSet() {
        log.add("8. InitializingBean.afterPropertiesSet");
    }

    public void customInit() {
        log.add("9. @Bean(initMethod)");
    }

    @Override
    public String greet(String name) {
        return greeting + ", " + name;
    }

    @PreDestroy
    void preDestroy() {
        log.add("D1. @PreDestroy");
    }

    @Override
    public void destroy() {
        log.add("D2. DisposableBean.destroy");
    }

    public void customDestroy() {
        log.add("D3. @Bean(destroyMethod)");
    }
}
