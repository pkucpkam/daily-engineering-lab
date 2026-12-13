package lab.performance.profiling;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProfilingLabTest {

    @Test
    void slowAndFixedProduceTheSameJson() {
        OrderService slow = new OrderService(OrderService.Options.SLOW, 0);
        OrderService fixed = new OrderService(OrderService.Options.FIXED, 0);
        for (int i = 0; i < 50; i++) {
            assertThat(fixed.handle(OrderService.sampleOrder(i))).isEqualTo(slow.handle(OrderService.sampleOrder(i)));
        }
    }

    @Test
    void wallClockSeesTheLockThatCpuProfileMisses() throws Exception {
        ProfilingLabRunner.RunResult r = ProfilingLabRunner.run(OrderService.Options.SLOW, 3, true);
        PoorMansSampler s = r.sampler();
        double auditWall = s.inclusivePercent(PoorMansSampler.Mode.WALL, "OrderService.audit");
        double auditCpu = s.inclusivePercent(PoorMansSampler.Mode.CPU, "OrderService.audit");
        // 8 thread xếp hàng chờ một lock → phần lớn thời gian (wall) nằm trong audit, gần như không có CPU
        assertThat(auditWall).isGreaterThan(60.0);
        assertThat(auditCpu).isLessThan(auditWall / 3);
    }

    @Test
    void fixingOnlyTheCpuHotSpotsBarelyChangesThroughput() throws Exception {
        double slow = ProfilingLabRunner.run(OrderService.Options.SLOW, 2, false).throughput();
        double cpuOnly = ProfilingLabRunner.run(new OrderService.Options(true, true, false), 2, false).throughput();
        double all = ProfilingLabRunner.run(OrderService.Options.FIXED, 2, false).throughput();
        assertThat(cpuOnly).isLessThan(slow * 1.5);      // nút cổ chai là lock, không phải CPU
        assertThat(all).isGreaterThan(slow * 3);
    }
}
