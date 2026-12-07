package lab.concurrency.jmm;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JmmLabTest {

    @Test
    void plainStopLoopFailsVisibilityUnderJitWhileVolatileStopExitsImmediately() throws Exception {
        String plainResult = JmmLabRunner.runVisibilitySubprocess("plain").trim();
        String volatileResult = JmmLabRunner.runVisibilitySubprocess("volatile").trim();

        assertThat(plainResult).isEqualTo("PLAIN_STOP_EXITED=false");
        assertThat(volatileResult).isEqualTo("VOLATILE_STOP_EXITED=true");
    }

    @Test
    void volatilePreventsZeroZeroStoreLoadReordering() throws Exception {
        var report = ReorderingDemo.runExperiment(5_000);
        assertThat(report.zeroZeroVolatileCount()).isZero();
    }

    @Test
    void safePublicationSingletonsReturnConsistentImmutableState() {
        var dcl1 = SafePublicationPatterns.SafeDclConfig.getInstance();
        var dcl2 = SafePublicationPatterns.SafeDclConfig.getInstance();
        assertThat(dcl1).isSameAs(dcl2);
        assertThat(dcl1.endpoint()).isEqualTo("https://payments.internal");
        assertThat(dcl1.timeoutMs()).isEqualTo(2000);

        var h1 = SafePublicationPatterns.HolderConfig.getInstance();
        var h2 = SafePublicationPatterns.HolderConfig.getInstance();
        assertThat(h1).isSameAs(h2);
        assertThat(h1.region()).isEqualTo("ap-southeast-1");
    }
}
