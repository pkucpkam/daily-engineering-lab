package lab.distributed.schema.solutions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import lab.distributed.schema.MiniRegistry;
import lab.distributed.schema.MiniRegistry.Mode;
import org.apache.avro.Schema;
import org.junit.jupiter.api.Test;

/** E6: ba phiên bản, từng cặp liền nhau đều ổn, nhưng v3 không đọc được v1. */
class TransitiveSolutionTest {
    private static Schema parse(String extraField) {
        return new Schema.Parser().parse("""
                {"type":"record","name":"OrderPlaced","namespace":"shop.events","fields":[
                 {"name":"orderId","type":"string"}%s]}""".formatted(extraField));
    }

    private final Schema v1 = parse("");
    private final Schema v2 = parse(",{\"name\":\"channel\",\"type\":\"string\",\"default\":\"WEB\"}");
    private final Schema v3 = parse(",{\"name\":\"channel\",\"type\":\"string\"}"); // "dọn" default vì v2 lúc nào cũng có

    @Test
    void pairwiseCompatibleButNotTransitive() {
        MiniRegistry backward = new MiniRegistry(Mode.BACKWARD);
        backward.register("s", v1);
        backward.register("s", v2);
        backward.register("s", v3); // được nhận
        assertThat(MiniRegistry.canRead(v3, v1)).isFalse(); // nhưng đọc lại topic từ đầu là chết

        MiniRegistry transitive = new MiniRegistry(Mode.FULL_TRANSITIVE);
        transitive.register("s", v1);
        transitive.register("s", v2);
        assertThatThrownBy(() -> transitive.register("s", v3)).isInstanceOf(IllegalArgumentException.class);
    }
}
