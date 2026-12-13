package lab.architecture.proxies;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.function.Consumer;

/** Proxy tự viết bằng java.lang.reflect.Proxy — đúng thứ Spring dùng cho "JDK dynamic proxy". */
public final class HandmadeProxy {
    private HandmadeProxy() {
    }

    @SuppressWarnings("unchecked")
    public static <T> T timing(Class<T> iface, T target, Consumer<String> sink) {
        InvocationHandler h = (proxy, method, args) -> {
            long t0 = System.nanoTime();
            try {
                return method.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();                    // trả lại exception gốc, không phải wrapper reflection
            } finally {
                sink.accept(method.getName() + " took " + (System.nanoTime() - t0) / 1_000 + "µs");
            }
        };
        return (T) Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[]{iface}, h);
    }
}
