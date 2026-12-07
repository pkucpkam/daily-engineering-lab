package lab.incident.metaspace;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;

/**
 * ClassLoader tách biệt cho từng lần deploy file WAR (child-first cho gói {@code warapp.*}),
 * mô phỏng WebappClassLoader / ModuleClassLoader của JBoss & Tomcat.
 */
public final class ChildFirstWarClassLoader extends URLClassLoader {

    private static final String WAR_PACKAGE_PREFIX = "lab.incident.metaspace.warapp.";

    public ChildFirstWarClassLoader(ClassLoader parent) {
        super(new URL[0], parent);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (!name.startsWith(WAR_PACKAGE_PREFIX)) {
            return super.loadClass(name, resolve);
        }
        synchronized (getClassLoadingLock(name)) {
            Class<?> already = findLoadedClass(name);
            if (already != null) {
                return already;
            }
            String resourcePath = name.replace('.', '/') + ".class";
            try (InputStream is = getParent().getResourceAsStream(resourcePath)) {
                if (is == null) {
                    throw new ClassNotFoundException(name);
                }
                byte[] bytes = is.readAllBytes();
                Class<?> defined = defineClass(name, bytes, 0, bytes.length);
                if (resolve) {
                    resolveClass(defined);
                }
                return defined;
            } catch (IOException ex) {
                throw new ClassNotFoundException("Failed to load " + name, ex);
            }
        }
    }
}

