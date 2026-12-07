package lab.incident.metaspace;

import java.lang.management.ClassLoadingMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;

/**
 * Bộ giả lập hot-redeploy trên App Server (JBoss / Tomcat):
 * - Thread pool server cố định ("http-worker-*") sống suốt vòng đời JVM.
 * - Mỗi lần redeploy tạo một ChildFirstWarClassLoader mới, nạp WarBillingBundle + 10 class con,
 *   và phục vụ request qua worker thread của app server.
 */
public final class WarContainerSimulator {

    public record RedeployMetrics(
            int redeploysCompleted,
            long totalLoadedClasses,
            long unloadedClasses,
            double metaspaceUsedMb) {
    }

    public static RedeployMetrics runRedeploys(int deployCount, boolean cleanCleanup, long delayPerDeployMs)
            throws Exception {
        AtomicInteger workerSeq = new AtomicInteger(1);
        ExecutorService httpPool = Executors.newFixedThreadPool(4, runnable -> {
            Thread t = new Thread(runnable, "http-worker-" + workerSeq.getAndIncrement());
            t.setDaemon(true);
            return t;
        });

        try {
            for (int deploy = 1; deploy <= deployCount; deploy++) {
                String version = "war-v" + deploy;
                try (ChildFirstWarClassLoader warCl = new ChildFirstWarClassLoader(
                        WarContainerSimulator.class.getClassLoader())) {
                    Class<?> bundleClass = warCl.loadClass("lab.incident.metaspace.warapp.WarBillingBundle");
                    @SuppressWarnings("unchecked")
                    BiFunction<String, Boolean, String> bundle = (BiFunction<String, Boolean, String>)
                            bundleClass.getConstructor(String.class).newInstance(version);

                    // Gửi 4 request lên 4 worker thread để bảo đảm cả pool phục vụ bản WAR hiện tại
                    Future<?>[] futures = new Future<?>[4];
                    for (int req = 0; req < 4; req++) {
                        final String reqId = "req-" + deploy + "-" + req;
                        futures[req] = httpPool.submit(() -> bundle.apply(reqId, cleanCleanup));
                    }
                    for (Future<?> f : futures) {
                        f.get();
                    }
                }

                if (deploy % 100 == 0) {
                    System.gc();
                    RedeployMetrics m = snapshot(deploy);
                    System.out.printf("deploy=%4d | metaspaceUsed=%5.2f MB | totalLoaded=%5d | unloaded=%5d%n",
                            m.redeploysCompleted(), m.metaspaceUsedMb(), m.totalLoadedClasses(), m.unloadedClasses());
                }
                if (delayPerDeployMs > 0) {
                    Thread.sleep(delayPerDeployMs);
                }
            }
            System.gc();
            return snapshot(deployCount);
        } finally {
            httpPool.shutdownNow();
        }
    }

    private static RedeployMetrics snapshot(int deploy) {
        ClassLoadingMXBean clBean = ManagementFactory.getClassLoadingMXBean();
        double metaspaceMb = 0.0;
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if ("Metaspace".equals(pool.getName()) && pool.getUsage() != null) {
                metaspaceMb = pool.getUsage().getUsed() / (1024.0 * 1024.0);
                break;
            }
        }
        return new RedeployMetrics(
                deploy,
                clBean.getTotalLoadedClassCount(),
                clBean.getUnloadedClassCount(),
                metaspaceMb
        );
    }
}
