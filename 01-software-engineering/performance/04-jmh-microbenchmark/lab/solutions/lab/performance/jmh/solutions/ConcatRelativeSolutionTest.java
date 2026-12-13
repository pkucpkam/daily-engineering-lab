package lab.performance.jmh.solutions;

import lab.performance.jmh.StringConcatBenchmark;
import org.junit.jupiter.api.Test;
import org.openjdk.jmh.results.RunResult;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import org.openjdk.jmh.runner.options.TimeValue;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * E7: biến benchmark thành "test hồi quy hiệu năng" — chỉ assert TƯƠNG ĐỐI (A nhanh hơn B ít nhất k lần),
 * không bao giờ assert tuyệt đối (ns) vì máy CI khác máy dev.
 * forks(0) chỉ để chạy nhanh trong test; số đo nghiêm túc luôn dùng fork ≥ 1 (java -jar target/benchmarks.jar).
 */
class ConcatRelativeSolutionTest {

    @Test
    void builderBeatsPlusInLoopByAnOrderOfMagnitudeAtThousandItems() throws Exception {
        Options opt = new OptionsBuilder()
                .include(StringConcatBenchmark.class.getSimpleName() + "\\.(plusInLoop|builder)$")
                .param("size", "1000")
                .forks(0)
                .warmupIterations(3).warmupTime(TimeValue.milliseconds(300))
                .measurementIterations(3).measurementTime(TimeValue.milliseconds(300))
                .build();
        Collection<RunResult> results = new Runner(opt).run();

        Map<String, Double> score = new HashMap<>();
        for (RunResult r : results) {
            String name = r.getParams().getBenchmark();
            score.put(name.substring(name.lastIndexOf('.') + 1), r.getPrimaryResult().getScore());
        }
        System.out.printf("size=1000: plusInLoop = %.0f ns/op, builder = %.0f ns/op%n",
                score.get("plusInLoop"), score.get("builder"));
        assertThat(score.get("plusInLoop") / score.get("builder")).isGreaterThan(10.0);
    }
}
