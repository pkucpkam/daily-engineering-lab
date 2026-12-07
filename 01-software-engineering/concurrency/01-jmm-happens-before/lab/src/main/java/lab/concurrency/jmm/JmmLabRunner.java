package lab.concurrency.jmm;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Runner thực nghiệm cho CONC-01:
 * 1) Visibility bug với while (!plainStop) (chạy tiến trình con cô lập) vs volatileStop
 * 2) StoreLoad Reordering (0, 0) với biến thường vs volatile
 * 3) Safe Publication: DCL có volatile & Holder Idiom.
 */
public final class JmmLabRunner {

    public static void main(String[] args) throws Exception {
        System.out.println("=== [1] Visibility Bug: while (!plainStop) vs while (!volatileStop) ===");
        String plainOut = runVisibilitySubprocess("plain");
        String volatileOut = runVisibilitySubprocess("volatile");
        System.out.println("Non-volatile stop (chạy -server JIT): " + plainOut.trim());
        System.out.println("Volatile stop     (chạy -server JIT): " + volatileOut.trim());

        System.out.println("\n=== [2] StoreLoad Reordering Experiment (x=1;r1=y vs y=1;r2=x) ===");
        var reorder = ReorderingDemo.runExperiment(20_000);
        System.out.printf("Plain int (%d runs)          -> (r1=0, r2=0) count = %d%n",
                reorder.plainIterations(), reorder.zeroZeroPlainCount());
        System.out.printf("Volatile int (%d runs)       -> (vr1=0, vr2=0) count = %d%n",
                reorder.volatileIterations(), reorder.zeroZeroVolatileCount());

        System.out.println("\n=== [3] Safe Publication ===");
        var dcl = SafePublicationPatterns.SafeDclConfig.getInstance();
        var holder = SafePublicationPatterns.HolderConfig.getInstance();
        System.out.printf("SafeDCL=%s (%d ms) | Holder=%s%n",
                dcl.endpoint(), dcl.timeoutMs(), holder.region());
    }

    public static String runVisibilitySubprocess(String mode) throws Exception {
        String javaExe = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String codeLocation = Path.of(
                VisibilityStopLoopDemo.class.getProtectionDomain().getCodeSource().getLocation().toURI()
        ).toString();
        Process proc = new ProcessBuilder(List.of(
                javaExe, "-cp", codeLocation, VisibilityStopLoopDemo.class.getName(), mode
        )).redirectErrorStream(true).start();

        String out;
        try (InputStream is = proc.getInputStream()) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            is.transferTo(buf);
            out = buf.toString(StandardCharsets.UTF_8);
        }
        proc.waitFor(10, TimeUnit.SECONDS);
        return out;
    }
}
