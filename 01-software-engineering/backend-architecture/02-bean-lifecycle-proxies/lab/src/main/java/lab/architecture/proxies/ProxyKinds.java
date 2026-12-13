package lab.architecture.proxies;

import org.springframework.aop.support.AopUtils;

public final class ProxyKinds {
    private ProxyKinds() {
    }

    public static String describe(Object o) {
        if (AopUtils.isJdkDynamicProxy(o)) return "JDK dynamic proxy (" + o.getClass().getSimpleName() + ")";
        if (AopUtils.isCglibProxy(o)) return "CGLIB subclass (" + o.getClass().getSimpleName() + ")";
        return "object thật (" + o.getClass().getSimpleName() + ")";
    }
}
