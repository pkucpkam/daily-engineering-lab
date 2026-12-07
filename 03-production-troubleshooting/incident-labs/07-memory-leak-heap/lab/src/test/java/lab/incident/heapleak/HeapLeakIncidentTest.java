package lab.incident.heapleak;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class HeapLeakIncidentTest {

    @Test
    void fixedModeKeepsCacheAndListenersBoundedAcrossThousandsOfRequests() {
        OrderDispatchEngine fixed = new OrderDispatchEngine(true, 64);
        for (int i = 0; i < 2_500; i++) {
            fixed.processOrderRequest("ORD-" + i, 32 * 1024, 16 * 1024);
        }

        assertThat(fixed.cachedEntriesCount()).isEqualTo(64);
        assertThat(fixed.activeListenerCount()).isZero();
    }

    @Test
    void buggyModeLeaksCacheEntriesAndListenersAndCrashesWithOomUnder48MbHeap() throws Exception {
        OrderDispatchEngine buggy = new OrderDispatchEngine(false, 64);
        for (int i = 0; i < 50; i++) {
            buggy.processOrderRequest("ORD-" + i, 4 * 1024, 2 * 1024);
        }
        assertThat(buggy.cachedEntriesCount()).isEqualTo(50);
        assertThat(buggy.activeListenerCount()).isEqualTo(50);

        String javaExe = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("java.class.path");

        List<String> cmd = new ArrayList<>();
        cmd.add(javaExe);
        cmd.add("-Xmx48m");
        cmd.add("-cp");
        cmd.add(classpath);
        cmd.add(OrderDispatchServiceApp.class.getName());
        cmd.add("--mode=buggy");
        cmd.add("--requests=1500");
        cmd.add("--delayMs=0");

        Process proc = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String output;
        try (InputStream is = proc.getInputStream()) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            is.transferTo(buf);
            output = buf.toString(StandardCharsets.UTF_8);
        }
        boolean finished = proc.waitFor(20, TimeUnit.SECONDS);
        assertThat(finished).isTrue();
        assertThat(proc.exitValue()).isNotZero();
        assertThat(output).contains("OutOfMemoryError");
    }
}

