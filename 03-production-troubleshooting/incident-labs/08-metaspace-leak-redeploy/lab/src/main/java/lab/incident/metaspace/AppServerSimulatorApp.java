package lab.incident.metaspace;

/**
 * Runner mô phỏng App Server thực hiện nhiều lần hot-redeploy WAR.
 * Tham số: {@code --mode=buggy|fixed --redeploys=600 --delayMs=0}
 */
public final class AppServerSimulatorApp {

    public static void main(String[] args) throws Exception {
        String mode = "buggy";
        int redeploys = 1_500;
        long delayMs = 0;

        for (String arg : args) {
            if (arg.startsWith("--mode=")) {
                mode = arg.substring("--mode=".length());
            } else if (arg.startsWith("--redeploys=")) {
                redeploys = Integer.parseInt(arg.substring("--redeploys=".length()));
            } else if (arg.startsWith("--delayMs=")) {
                delayMs = Long.parseLong(arg.substring("--delayMs=".length()));
            }
        }

        boolean cleanCleanup = "fixed".equalsIgnoreCase(mode);
        System.out.printf("Starting app-server hot-redeploy simulator | mode=%s | targetRedeploys=%d%n",
                mode, redeploys);

        try {
            var finalMetrics = WarContainerSimulator.runRedeploys(redeploys, cleanCleanup, delayMs);
            System.out.printf("Finished %d redeploys cleanly | mode=%s | metaspaceUsed=%.2f MB | unloaded=%d%n",
                    finalMetrics.redeploysCompleted(), mode, finalMetrics.metaspaceUsedMb(),
                    finalMetrics.unloadedClasses());
        } catch (OutOfMemoryError oom) {
            System.err.println("FATAL " + oom.getClass().getName() + ": " + oom.getMessage());
            oom.printStackTrace(System.err);
            System.exit(2);
        }
    }
}
