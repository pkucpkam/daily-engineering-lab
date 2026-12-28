package lab.distributed.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import lab.distributed.schema.MiniRegistry.Mode;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.junit.jupiter.api.Test;

class MiniRegistryTest {
    private final Schema v1 = AvroCodec.load("order-v1");
    private final Schema optional = AvroCodec.load("order-v2-optional");
    private final Schema required = AvroCodec.load("order-bad-required");
    private final Schema removedAmount = AvroCodec.load("order-removed");

    private boolean accepts(Mode mode, Schema... versions) {
        MiniRegistry registry = new MiniRegistry(mode);
        try {
            for (Schema version : versions) registry.register("orders-value", version);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @Test
    void modesDecideWhichChangeIsAllowed() {
        assertThat(accepts(Mode.FULL, v1, optional)).isTrue();
        assertThat(accepts(Mode.BACKWARD, v1, required)).isFalse(); // thêm trường bắt buộc
        assertThat(accepts(Mode.FORWARD, v1, required)).isTrue();
        assertThat(accepts(Mode.BACKWARD, optional, removedAmount)).isTrue(); // xóa trường bắt buộc
        assertThat(accepts(Mode.FORWARD, optional, removedAmount)).isFalse();
    }

    @Test
    void messageCarriesSchemaIdSoReaderNeverGuesses() {
        MiniRegistry registry = new MiniRegistry(Mode.FULL);
        int id1 = registry.register("orders-value", v1);
        int id2 = registry.register("orders-value", optional);
        GenericRecord record = new GenericData.Record(optional);
        record.put("orderId", "DH-1");
        record.put("amount", 10L);
        byte[] message = registry.serialize(id2, record);
        assertThat(id1).isEqualTo(1);
        assertThat(registry.deserialize(message, v1).get("amount")).isEqualTo(10L);
    }

    @Test
    void plainJsonOnTheTopicIsAPoisonPill() {
        MiniRegistry registry = new MiniRegistry(Mode.FULL);
        assertThatThrownBy(() -> registry.deserialize("{\"orderId\":1}".getBytes(), v1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
