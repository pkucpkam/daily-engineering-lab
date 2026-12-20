package lab.architecture.errors.contract;

import java.nio.file.Path;
import java.util.List;

/**
 * Cổng CI: so contract đã phát hành với contract đề xuất; có BREAKING → exit code 1 (pipeline đỏ).
 * mvn -q exec:java -Dexec.args="contract/orders-api.yaml src/test/resources/proposals/breaking.yaml"
 */
public final class BreakingChangeCheck {
    public static void main(String[] args) throws Exception {
        String base = args.length > 0 ? args[0] : "contract/orders-api.yaml";
        String proposed = args.length > 1 ? args[1] : "src/test/resources/proposals/breaking.yaml";
        List<BreakingChangeDetector.Finding> all = BreakingChangeDetector.compare(
                BreakingChangeDetector.load(Path.of(base)), BreakingChangeDetector.load(Path.of(proposed)));
        System.out.println("== " + base + "  →  " + proposed);
        all.forEach(f -> System.out.println("  " + f));
        long breaking = BreakingChangeDetector.breaking(all).size();
        System.out.printf("== %d BREAKING, %d WARNING%n", breaking, all.size() - breaking);
        if (breaking > 0) System.exit(1);
    }
}
