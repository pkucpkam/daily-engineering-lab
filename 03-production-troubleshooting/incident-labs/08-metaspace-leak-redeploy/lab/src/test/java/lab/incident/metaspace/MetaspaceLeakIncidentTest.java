package lab.incident.metaspace;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class MetaspaceLeakIncidentTest {

    @Test
    void fixedModeUnloadsOldWarClassLoadersAcrossRedeploys() throws Exception {
        var metrics = WarContainerSimulator.runRedeploys(80, true, 0);
        // Mỗi redeploy nạp 11 class trong warapp.* -> ít nhất vài trăm class cũ phải được unload
        assertThat(metrics.unloadedClasses()).isGreaterThanOrEqualTo(400);
    }

    @Test
    void buggyModeExhaustsMetaspace22MbUnderRepeatedHotRedeploys() throws Exception {
        String javaExe = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("java.class.path");

        List<String> cmd = new ArrayList<>();
        cmd.add(javaExe);
        cmd.add("-XX:MaxMetaspaceSize=20m");
        cmd.add("-cp");
        cmd.add(classpath);
        cmd.add(AppServerSimulatorApp.class.getName());
        cmd.add("--mode=buggy");
        cmd.add("--redeploys=1500");
        cmd.add("--delayMs=0");

        Process proc = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String output;
        try (InputStream is = proc.getInputStream()) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            is.transferTo(buf);
            output = buf.toString(StandardCharsets.UTF_8);
        }
        boolean finished = proc.waitFor(25, TimeUnit.SECONDS);
        assertThat(finished).isTrue();
        assertThat(proc.exitValue()).isNotZero();
        assertThat(output).contains("OutOfMemoryError");
        assertThat(output).contains("Metaspace");
    }
}
